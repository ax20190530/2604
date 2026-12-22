<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import OpenLayersMap from './map-widget/OpenLayersMap.vue'
import { api } from '../api/client'
import { useLiveRefresh } from '../composables/useLiveRefresh'
import { streamState } from '../composables/useConsoleStream'
import {
  EVENT_TYPE,
  formatTime
} from '../utils/format'
import {
  resolveRegisteredAt,
  terminalIdentity,
  terminalIp,
  terminalNetworkVersion,
  terminalSignal
} from '../utils/terminalProfile'

const emit = defineEmits(['open-terminal', 'goto-alarms'])

const situation = ref(null)
const satellites = ref([])
const spotBeamsB = ref([])
const spotBeamsG = ref([])
const mapTerminals = ref([])
const registrations = ref([])
const error = ref('')
const loading = ref(true)

const summary = computed(() => situation.value?.summary || {})
const channels = computed(() => situation.value?.channels || [])
// 态势大屏仅展示接收 3 路 + 发射 4 路，采用长条卡片；后端资源池仍保持完整容量
const RECEIVE_DISPLAY_COUNT = 3
const TRANSMIT_DISPLAY_COUNT = 4
const receiveChannels = computed(() =>
  channels.value
    .filter((item) => item.linkType ? item.linkType === 'RECEIVE' : item.channelNo <= 6)
    .sort((a, b) => (a.linkNo || a.channelNo) - (b.linkNo || b.channelNo))
    .slice(0, RECEIVE_DISPLAY_COUNT)
)
const transmitChannels = computed(() =>
  channels.value
    .filter((item) => item.linkType ? item.linkType === 'TRANSMIT' : item.channelNo > 6)
    .sort((a, b) => (a.linkNo || a.channelNo) - (b.linkNo || b.channelNo))
    .slice(0, TRANSMIT_DISPLAY_COUNT)
)
// 终端资源模块补充模拟终端用于展示在线/离线/未注册等状态（模拟终端仅展示，不打开真实详情）
const SIMULATED_TERMINALS = [
  {
    account: 'relay02',
    online: false,
    registered: true,
    channelNo: 3,
    satelliteId: 'SAT-03',
    spotBeamId: 'BEAM-B-03',
    longitude: 87.12,
    latitude: 32.45,
    lastSeen: '2026-12-22T14:48:10',
    registeredAt: '2026-12-20T09:18:36',
    simulated: true
  },
  {
    account: 'field03',
    online: false,
    registered: true,
    channelNo: 4,
    satelliteId: 'SAT-04',
    spotBeamId: 'BEAM-B-04',
    longitude: 89.35,
    latitude: 35.1,
    lastSeen: '2026-12-22T14:35:22',
    registeredAt: '2026-12-20T10:42:05',
    simulated: true
  },
  {
    account: 'spare04',
    online: false,
    registered: false,
    channelNo: null,
    satelliteId: null,
    spotBeamId: null,
    longitude: null,
    latitude: null,
    lastSeen: '2026-12-22T13:12:08',
    registeredAt: null,
    simulated: true
  },
  {
    account: 'relay05',
    online: false,
    registered: true,
    channelNo: 5,
    satelliteId: 'SAT-01',
    spotBeamId: 'BEAM-B-05',
    longitude: 83.2,
    latitude: 29.88,
    lastSeen: '2026-12-22T14:20:41',
    registeredAt: '2026-12-21T08:26:14',
    simulated: true
  },
  {
    account: 'field06',
    online: false,
    registered: true,
    channelNo: 6,
    satelliteId: 'SAT-02',
    spotBeamId: 'BEAM-B-06',
    longitude: 91.05,
    latitude: 37.66,
    lastSeen: '2026-12-22T12:58:16',
    registeredAt: '2026-12-21T11:03:47',
    simulated: true
  }
]
const terminalList = computed(() =>
  [...mapTerminals.value, ...SIMULATED_TERMINALS].sort((a, b) => {
    const weight = (item) => (item.online ? 0 : item.registered ? 1 : 2)
    return weight(a) - weight(b) || String(a.account).localeCompare(String(b.account))
  })
)
// 终端资源模块仅展示 2 个终端（在线优先），卡片放大展示完整信息
const displayedTerminals = computed(() => terminalList.value.slice(0, 2))
const onlineTerminalCount = computed(() => terminalList.value.filter((item) => item.online).length)
const offlineRegisteredTerminalCount = computed(
  () => terminalList.value.filter((item) => !item.online && item.registered).length
)
const unregisteredTerminalCount = computed(
  () => terminalList.value.filter((item) => !item.registered).length
)

function terminalStatusLabel(terminal) {
  if (terminal.online) return '在线'
  return terminal.registered ? '离线' : '未注册'
}

function terminalRowClass(terminal) {
  if (terminal.online) return 'is-online'
  return terminal.registered ? 'is-offline' : 'is-unregistered'
}

function formatCoord(value, axis) {
  if (value === null || value === undefined || value === '') return null
  const num = Number(value)
  if (Number.isNaN(num)) return null
  const dir = axis === 'lon' ? (num >= 0 ? 'E' : 'W') : (num >= 0 ? 'N' : 'S')
  return `${Math.abs(num).toFixed(2)}°${dir}`
}

function terminalCoordValue(terminal, axis) {
  return formatCoord(terminal[axis === 'lon' ? 'longitude' : 'latitude'], axis) || '—'
}

// 终端在通话中占用窄点波束，其余时间位于区域波束范围内
const voiceAccounts = computed(
  () =>
    new Set(
      (situation.value?.channels || [])
        .filter((item) => item.account && item.activity === 'VOICE')
        .map((item) => item.account)
    )
)

function terminalCurrentBeam(terminal) {
  if (!terminal.registered) return '—'
  if (voiceAccounts.value.has(terminal.account)) {
    return `窄点波束 ${selectedNarrowBeamId.value ?? DEFAULT_NARROW_BEAM_ID}`
  }
  return `区域波束 ${selectedRegionalBeamId.value ?? DEFAULT_REGIONAL_BEAM_ID}`
}

function terminalRegisteredAt(terminal) {
  const time = resolveRegisteredAt(terminal, registrations.value)
  return time ? formatTime(time) : '—'
}

function openTerminalRow(terminal) {
  if (!terminal || terminal.simulated) return
  emit('open-terminal', terminal.account)
}
const recentEvents = computed(() =>
  (situation.value?.recentEvents || [])
    .filter((item) => item.type !== 'balance.updated')
    .filter((item) => !/额度|余额|计费|充值/.test(`${item.title || ''}${item.detail || ''}`))
)

async function load() {
  try {
    const [snapshot, map, registrationList] = await Promise.all([
      api.situation(),
      api.mapOverview(),
      api.registrations().catch(() => [])
    ])
    situation.value = snapshot
    satellites.value = map?.satellites || []
    spotBeamsB.value = map?.spotBeamsB || []
    spotBeamsG.value = map?.spotBeamsG || []
    mapTerminals.value = map?.terminals || []
    registrations.value = Array.isArray(registrationList) ? registrationList : []
    ensureBeamSelection()
    error.value = ''
  } catch (e) {
    error.value = e.message || '运行态势加载失败'
  } finally {
    loading.value = false
  }
}

useLiveRefresh(load)

/* ---------------- 地图功能区：卫星 / 区域波束 / 窄点波束 ---------------- */
const DEFAULT_SATELLITE_ID = 5
const DEFAULT_REGIONAL_BEAM_ID = 241
const DEFAULT_NARROW_BEAM_ID = 84

const selectedSatelliteId = ref(DEFAULT_SATELLITE_ID)
const selectedRegionalBeamId = ref(DEFAULT_REGIONAL_BEAM_ID)
// 窄点默认选中 84，但图层默认不勾选（不显示），由地图图层开关控制显隐
const selectedNarrowBeamId = ref(DEFAULT_NARROW_BEAM_ID)
const beamSettingsOpen = ref(false)

const mapLocation = computed(() => ({ satelliteId: selectedSatelliteId.value }))

const satelliteOptions = computed(() =>
  satellites.value.map((item) => {
    const id = item.satelliteId ?? item.id
    const name = item.name || `卫星 ${id}`
    const location = item.location ? ` · ${item.location}` : ''
    return { value: id, label: `${id} ${name}`, fullLabel: `${id} ${name}${location}` }
  })
)

const selectedSatelliteTitle = computed(() => {
  const item = satelliteOptions.value.find(
    (option) => String(option.value) === String(selectedSatelliteId.value)
  )
  return item ? item.fullLabel : `卫星 ${selectedSatelliteId.value}`
})

const satelliteBeams = computed(() =>
  spotBeamsB.value.filter(
    (item) => String(item.satelliteId) === String(selectedSatelliteId.value)
  )
)

const regionalBeamOptions = computed(() =>
  satelliteBeams.value
    .filter((item) => item.beamType === 1)
    .map((item) => ({ value: item.spotBeamId, label: `${item.spotBeamId}` }))
    .sort((a, b) => a.value - b.value)
)

const narrowBeamOptions = computed(() =>
  satelliteBeams.value
    .filter((item) => item.beamType !== 1)
    .map((item) => ({ value: item.spotBeamId, label: `${item.spotBeamId}` }))
    .sort((a, b) => a.value - b.value)
)

function hasBeamValue(value) {
  return value !== null && value !== undefined && value !== ''
}

function pickRegionalFallback(ids) {
  if (
    String(selectedSatelliteId.value) === String(DEFAULT_SATELLITE_ID) &&
    ids.includes(DEFAULT_REGIONAL_BEAM_ID)
  ) {
    return DEFAULT_REGIONAL_BEAM_ID
  }
  return ids.length ? ids[0] : null
}

function pickNarrowFallback(ids) {
  if (
    String(selectedSatelliteId.value) === String(DEFAULT_SATELLITE_ID) &&
    ids.includes(DEFAULT_NARROW_BEAM_ID)
  ) {
    return DEFAULT_NARROW_BEAM_ID
  }
  return ids.length ? ids[0] : null
}

function ensureBeamSelection() {
  if (!satellites.value.length) return
  const satExists = satellites.value.some(
    (item) => String(item.satelliteId ?? item.id) === String(selectedSatelliteId.value)
  )
  if (!satExists) {
    const first = satellites.value.find((item) => String(item.satelliteId ?? item.id) === '5') || satellites.value[0]
    selectedSatelliteId.value = first.satelliteId ?? first.id
  }
  const regionalIds = regionalBeamOptions.value.map((item) => item.value)
  if (hasBeamValue(selectedRegionalBeamId.value) && !regionalIds.includes(selectedRegionalBeamId.value)) {
    selectedRegionalBeamId.value = pickRegionalFallback(regionalIds)
  }
  const narrowIds = narrowBeamOptions.value.map((item) => item.value)
  if (hasBeamValue(selectedNarrowBeamId.value) && !narrowIds.includes(selectedNarrowBeamId.value)) {
    selectedNarrowBeamId.value = pickNarrowFallback(narrowIds)
  }
}

function handleSatelliteChange() {
  const regionalIds = regionalBeamOptions.value.map((item) => item.value)
  if (!hasBeamValue(selectedRegionalBeamId.value) || !regionalIds.includes(selectedRegionalBeamId.value)) {
    selectedRegionalBeamId.value = pickRegionalFallback(regionalIds)
  }
  const narrowIds = narrowBeamOptions.value.map((item) => item.value)
  if (!hasBeamValue(selectedNarrowBeamId.value) || !narrowIds.includes(selectedNarrowBeamId.value)) {
    selectedNarrowBeamId.value = pickNarrowFallback(narrowIds)
  }
}

function handleTerminalClick(terminal) {
  if (terminal?.account) emit('open-terminal', terminal.account)
}

/* ---------------- 信道资源辅助展示 ---------------- */
function pad2(value) {
  return Number(value) < 10 ? `0${value}` : `${value}`
}

function channelClass(channel) {
  if (channel.status === 'FREE') return 'is-free'
  if (channel.activity === 'DATA') return 'is-data'
  if (channel.activity === 'VOICE') return 'is-voice'
  return 'is-occupied'
}

function linkLabel(channel, prefix) {
  return `${prefix}${pad2(channel.linkNo ?? channel.channelNo)}`
}

function formatFrameCount(value) {
  if (value === null || value === undefined) return '—'
  return Number(value).toLocaleString('en-US')
}

function formatBitErrorRate(value) {
  if (value === null || value === undefined) return '—'
  return Number(value).toExponential(1)
}

function formatAmplitude(value) {
  if (value === null || value === undefined) return '—'
  return `${Number(value).toFixed(1)} dBm`
}

// 发射 4 路波束类型与波束号按路序固定：TX01 全球波束（跟随当前选择的卫星）、TX02/TX03 区域波束 241、TX04 窄点波束 84
// 指标顺序统一为：通道类型、卫星/波束、频点、帧计数
const TRANSMIT_BEAM_LAYOUT = [
  { type: '全球波束' },
  { type: '区域波束', beam: '241' },
  { type: '区域波束', beam: '241' },
  { type: '窄点波束', beam: '84' }
]

function transmitMetrics(channel, index) {
  const spec = TRANSMIT_BEAM_LAYOUT[index] || TRANSMIT_BEAM_LAYOUT[0]
  const freq = { label: '频点', value: channel.globalFrequency || '—' }
  const frame = { label: '帧计数', value: formatFrameCount(channel.frameCount) }
  const type = { label: '通道类型', value: spec.type }
  if (index === 0) {
    return [type, { label: '卫星', value: selectedSatelliteId.value ?? '—' }, freq, frame]
  }
  const beam = { label: '波束', value: spec.beam }
  return [type, beam, freq, frame]
}

// 接收 3 路波束类型、波束号与频点按路序固定，幅度/误码率/帧计数取信道遥测
const RECEIVE_BEAM_LAYOUT = [
  { type: '区域波束', beam: '241', frequency: '1616.50 MHz' },
  { type: '区域波束', beam: '241', frequency: '1636.50 MHz' },
  { type: '窄点波束', beam: '84', frequency: '1656.50 MHz' }
]

function receiveMetrics(channel, index) {
  const spec = RECEIVE_BEAM_LAYOUT[index] || RECEIVE_BEAM_LAYOUT[0]
  return [
    { label: '通道类型', value: spec.type },
    { label: '波束', value: spec.beam },
    { label: '频点', value: spec.frequency },
    { label: '幅度', value: formatAmplitude(channel.signalAmplitude) },
    { label: '误码率', value: formatBitErrorRate(channel.bitErrorRate) },
    { label: '帧计数', value: formatFrameCount(channel.frameCount) }
  ]
}

/* ---------------- 地图全屏 ---------------- */
const mapCardRef = ref(null)
const isFullscreen = ref(false)

async function toggleFullscreen() {
  const element = mapCardRef.value
  if (!element) return
  try {
    if (document.fullscreenElement === element) {
      await document.exitFullscreen()
      return
    }
    const request = element.requestFullscreen || element.webkitRequestFullscreen
    if (request) await request.call(element)
  } catch (e) {
    // 浏览器策略拒绝时静默忽略
  }
}

function syncFullscreen() {
  isFullscreen.value = document.fullscreenElement === mapCardRef.value
}

onMounted(() => document.addEventListener('fullscreenchange', syncFullscreen))
onBeforeUnmount(() => document.removeEventListener('fullscreenchange', syncFullscreen))
</script>

<template>
  <div class="situation-panel">
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon style="margin-bottom: 14px" />

    <div class="kpi-row">
      <div class="kpi-card kpi-card--setting">
        <div class="kpi-label">卫星与波束</div>
        <div class="kpi-selections">
          <span class="sel-chip" :title="selectedSatelliteTitle">
            <em>卫星</em>
            <b>{{ selectedSatelliteId }}</b>
          </span>
          <span class="sel-chip" :title="`区域波束 ${selectedRegionalBeamId ?? '未选择'}`">
            <em>区域波束</em>
            <b>{{ selectedRegionalBeamId ?? '—' }}</b>
          </span>
          <span class="sel-chip" :title="`窄点波束 ${selectedNarrowBeamId ?? '未选择'}`">
            <em>窄点波束</em>
            <b>{{ selectedNarrowBeamId ?? '—' }}</b>
          </span>
        </div>
        <el-popover
          v-model:visible="beamSettingsOpen"
          placement="bottom-start"
          :width="372"
          trigger="click"
          popper-class="beam-setting-popper"
        >
          <template #reference>
            <button class="kpi-gear" type="button" title="态势展示设置" aria-label="态势展示设置">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <circle cx="12" cy="12" r="3" />
                <path d="M19.4 15a1.7 1.7 0 0 0 .34 1.87l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.7 1.7 0 0 0-1.87-.34 1.7 1.7 0 0 0-1.03 1.56V21a2 2 0 1 1-4 0v-.09a1.7 1.7 0 0 0-1.11-1.56 1.7 1.7 0 0 0-1.87.34l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.7 1.7 0 0 0 .34-1.87 1.7 1.7 0 0 0-1.56-1.03H3a2 2 0 1 1 0-4h.09a1.7 1.7 0 0 0 1.56-1.11 1.7 1.7 0 0 0-.34-1.87l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.7 1.7 0 0 0 1.87.34h.08A1.7 1.7 0 0 0 10.09 3V3a2 2 0 1 1 4 0v.09a1.7 1.7 0 0 0 1.03 1.56 1.7 1.7 0 0 0 1.87-.34l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.7 1.7 0 0 0-.34 1.87v.08a1.7 1.7 0 0 0 1.56 1.03H21a2 2 0 1 1 0 4h-.09a1.7 1.7 0 0 0-1.51 1.03z" />
              </svg>
            </button>
          </template>
          <div class="beam-setting">
            <div class="beam-setting-head">
              <strong>卫星与波束设置</strong>
              <span>选择后同步地图高亮，后续可继续扩展更多展示设置</span>
            </div>
            <div class="beam-setting-fields">
              <div class="beam-setting-field">
                <span class="beam-field-label">卫星</span>
                <el-select
                  v-model="selectedSatelliteId"
                  size="small"
                  placeholder="请选择卫星"
                  @change="handleSatelliteChange"
                >
                  <el-option
                    v-for="item in satelliteOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  >{{ item.fullLabel }}</el-option>
                </el-select>
              </div>
              <div class="beam-setting-field">
                <span class="beam-field-label">区域波束</span>
                <el-select
                  v-model="selectedRegionalBeamId"
                  size="small"
                  filterable
                  clearable
                  :disabled="!regionalBeamOptions.length"
                  :placeholder="regionalBeamOptions.length ? '请选择' : '无可用区域波束'"
                >
                  <el-option
                    v-for="item in regionalBeamOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </el-select>
              </div>
              <div class="beam-setting-field">
                <span class="beam-field-label">窄点波束</span>
                <el-select
                  v-model="selectedNarrowBeamId"
                  size="small"
                  filterable
                  clearable
                  :disabled="!narrowBeamOptions.length"
                  :placeholder="narrowBeamOptions.length ? '请选择' : '无可用窄点波束'"
                >
                  <el-option
                    v-for="item in narrowBeamOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </el-select>
              </div>
            </div>
            <div class="beam-setting-foot">
              当前：卫星 {{ selectedSatelliteId }} · 区域波束 {{ selectedRegionalBeamId ?? '未选' }} · 窄点波束 {{ selectedNarrowBeamId ?? '未选' }}
            </div>
          </div>
        </el-popover>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">进行中通话</div>
        <div class="kpi-value" :class="{ warn: summary.ringingCalls > 0 }">{{ summary.activeCalls ?? 0 }}</div>
        <div class="kpi-extra">振铃中 {{ summary.ringingCalls ?? 0 }}</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">活跃数据连接</div>
        <div class="kpi-value">{{ summary.activeDataSessions ?? 0 }}</div>
        <div class="kpi-extra">基站数据会话台账实时统计</div>
      </div>
      <button class="kpi-card kpi-action" type="button" @click="emit('goto-alarms')">
        <div class="kpi-label">未确认告警</div>
        <div class="kpi-value" :class="{ danger: summary.openAlarms > 0 }">{{ summary.openAlarms ?? 0 }}</div>
        <div class="kpi-extra">点击前往告警中心 →</div>
      </button>
    </div>

    <div class="situation-grid">
      <div class="main-col">
        <section ref="mapCardRef" class="panel map-card">
          <header class="module-head">
            <span class="module-tag" aria-hidden="true">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <circle cx="12" cy="12" r="9" />
                <path d="M3 12h18M12 3c2.5 2.5 4 5.6 4 9s-1.5 6.5-4 9c-2.5-2.5-4-5.6-4-9s1.5-6.5 4-9Z" />
              </svg>
            </span>
            <h3>卫星覆盖与终端位置</h3>
            <div class="map-tools">
              <button
                class="map-action"
                type="button"
                :title="isFullscreen ? '退出全屏（Esc）' : '地图全屏'"
                @click="toggleFullscreen"
              >
                <svg v-if="!isFullscreen" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
                  <path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5" />
                </svg>
                <svg v-else width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
                  <path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5" />
                </svg>
              </button>
            </div>
          </header>
          <div class="map-box">
            <OpenLayersMap
              v-if="!loading"
              :satellite-list="satellites"
              :spot-beam-data-b="spotBeamsB"
              :spot-beam-data-g="spotBeamsG"
              :terminals="mapTerminals"
              :location="mapLocation"
              :selected-satellite-id="selectedSatelliteId"
              :selected-regional-beam-id="selectedRegionalBeamId"
              :selected-narrow-beam-id="selectedNarrowBeamId"
              selection-controlled
              height="100%"
              @terminal-click="handleTerminalClick"
            />
            <div v-else class="map-state">正在加载卫星与终端位置…</div>
          </div>
        </section>

        <section class="panel event-panel">
          <header class="module-head">
            <span class="module-tag" aria-hidden="true">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M3 12h4l2-7 4 14 2-7h6" />
              </svg>
            </span>
            <h3>实时事件</h3>
            <span class="sub">
              最新 {{ recentEvents.length }} 条 ·
              <span :class="streamState.connected ? 'stream-ok' : 'stream-warn'">
                {{ streamState.connected ? '实时通道已连接' : streamState.reconnecting ? '实时通道重连中' : '实时通道未连接' }}
              </span>
            </span>
          </header>
          <div class="event-body">
            <div v-if="!recentEvents.length" class="empty-line">暂无实时事件。</div>
            <ul class="event-list">
              <li v-for="event in recentEvents" :key="event.id" class="event-row">
                <div class="event-top">
                  <el-tag size="small" effect="plain">{{ EVENT_TYPE[event.type] || event.type }}</el-tag>
                  <span class="event-account">{{ event.account || '系统' }}</span>
                  <span class="event-time">{{ formatTime(event.time) }}</span>
                </div>
                <div class="event-body-row">
                  <span class="event-title">{{ event.title }}</span>
                  <span class="event-detail">{{ event.detail || '—' }}</span>
                </div>
              </li>
            </ul>
          </div>
        </section>
      </div>

      <div class="side-col">
        <section class="panel side-card channel-panel">
          <header class="module-head">
            <span class="module-tag" aria-hidden="true">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M12 11v10M8 21h8" />
                <circle cx="12" cy="7" r="3" />
                <path d="M5.5 13.5a9.2 9.2 0 0 1 0-9M18.5 4.5a9.2 9.2 0 0 1 0 9" />
              </svg>
            </span>
            <h3>信道资源</h3>
            <div class="channel-guide">
              <span class="guide-item is-tx">
                <span class="link-badge is-tx">TX</span>
                <b>发射 {{ transmitChannels.length }} 路</b>
              </span>
              <span class="guide-item is-rx">
                <span class="link-badge is-rx">RX</span>
                <b>接收 {{ receiveChannels.length }} 路</b>
              </span>
            </div>
          </header>

          <div class="channel-body">
          <div class="link-group link-group--tx">
            <div class="link-list">
              <div
                v-for="(channel, index) in transmitChannels"
                :key="channel.channelNo"
                class="link-bar is-tx"
                :class="channelClass(channel)"
                :title="channel.status === 'FREE' ? `${channel.linkLabel || linkLabel(channel, 'TX')} · ${channel.satelliteId} / ${channel.spotBeamId} · 空闲` : `${channel.account} · ${channel.linkLabel || linkLabel(channel, 'TX')} · ${channel.satelliteId} / ${channel.spotBeamId}`"
              >
                <span class="ch-no">{{ channel.linkLabel || linkLabel(channel, 'TX') }}</span>
                <span class="ch-metrics ch-metrics--tx">
                  <span v-for="metric in transmitMetrics(channel, index)" :key="metric.label" class="ch-metric">
                    <em>{{ metric.label }}</em><b>{{ metric.value }}</b>
                  </span>
                </span>
              </div>
            </div>
          </div>

          <div class="link-group link-group--rx">
            <div class="link-list">
              <div
                v-for="(channel, index) in receiveChannels"
                :key="channel.channelNo"
                class="link-bar is-rx"
                :class="channelClass(channel)"
                :title="channel.status === 'FREE' ? `${channel.linkLabel || linkLabel(channel, 'RX')} · ${channel.satelliteId} / ${channel.spotBeamId} · 空闲` : `${channel.account} · ${channel.linkLabel || linkLabel(channel, 'RX')} · ${channel.satelliteId} / ${channel.spotBeamId}`"
              >
                <span class="ch-no">{{ channel.linkLabel || linkLabel(channel, 'RX') }}</span>
                <span class="ch-metrics ch-metrics--rx">
                  <span v-for="metric in receiveMetrics(channel, index)" :key="metric.label" class="ch-metric">
                    <em>{{ metric.label }}</em><b>{{ metric.value }}</b>
                  </span>
                </span>
              </div>
            </div>
          </div>
          </div>
        </section>

        <section class="panel side-card terminal-panel">
          <header class="module-head">
            <span class="module-tag" aria-hidden="true">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <rect x="7" y="3" width="10" height="18" rx="2" />
                <path d="M11 18h2" />
              </svg>
            </span>
            <h3>终端资源</h3>
            <span class="sub">在线 {{ onlineTerminalCount }} · 离线 {{ offlineRegisteredTerminalCount }} · 未注册 {{ unregisteredTerminalCount }} · 共 {{ terminalList.length }}</span>
          </header>
          <div class="terminal-body">
          <div v-if="!displayedTerminals.length" class="empty-line">暂无终端。</div>
          <div v-else class="terminal-list">
            <button
              v-for="terminal in displayedTerminals"
              :key="terminal.account"
              class="terminal-row"
              :class="[terminalRowClass(terminal), { 'is-simulated': terminal.simulated }]"
              type="button"
              :title="terminal.simulated ? `模拟终端 · 最近活跃 ${formatTime(terminal.lastSeen)}` : `点击查看 ${terminal.account} 详情 · 最近活跃 ${formatTime(terminal.lastSeen)}`"
              @click="openTerminalRow(terminal)"
            >
              <div class="term-head">
                <span class="term-dot" aria-hidden="true"></span>
                <strong class="term-account">{{ terminal.account }}</strong>
                <span class="term-badge">{{ terminalStatusLabel(terminal) }}</span>
              </div>
              <div class="term-grid">
                <div class="term-field">
                  <em>IMEI</em>
                  <b>{{ terminalIdentity(terminal).imei }}</b>
                </div>
                <div class="term-field">
                  <em>IMSI</em>
                  <b>{{ terminalIdentity(terminal).imsi }}</b>
                </div>
                <div class="term-field">
                  <em>终端IP</em>
                  <b>{{ terminalIp(terminal) }}</b>
                </div>
                <div class="term-field">
                  <em>网络版本</em>
                  <b>{{ terminalNetworkVersion(terminal) }}</b>
                </div>
                <div class="term-field">
                  <em>注册状态</em>
                  <b>{{ terminal.registered ? '已注册' : '未注册' }}</b>
                </div>
                <div class="term-field">
                  <em>信号强度</em>
                  <b>{{ terminalSignal(terminal) }}</b>
                </div>
                <div class="term-field">
                  <em>当前波束</em>
                  <b>{{ terminalCurrentBeam(terminal) }}</b>
                </div>
                <div class="term-field">
                  <em>注册时间</em>
                  <b class="term-time">{{ terminalRegisteredAt(terminal) }}</b>
                </div>
                <div class="term-field">
                  <em>经度</em>
                  <b>{{ terminalCoordValue(terminal, 'lon') }}</b>
                </div>
                <div class="term-field">
                  <em>纬度</em>
                  <b>{{ terminalCoordValue(terminal, 'lat') }}</b>
                </div>
              </div>
              <div class="term-foot">
                {{ terminal.simulated ? '模拟终端，仅作状态展示' : '点击查看详情与操作' }}
              </div>
            </button>
          </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.situation-panel {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 108px);
  min-height: 780px;
}

.kpi-row {
  flex: none;
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 8px;
}

.kpi-card {
  position: relative;
  display: block;
  text-align: left;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow);
  padding: 7px 12px;
  color: inherit;
  font: inherit;
}

.kpi-card--setting .kpi-label {
  padding-right: 32px;
  font-weight: 600;
  color: var(--text);
}

.kpi-selections {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-top: 9px;
}

.sel-chip {
  display: flex;
  flex-direction: row;
  align-items: baseline;
  justify-content: center;
  gap: 6px;
  min-width: 0;
  padding: 0;
  line-height: 1.2;
}

.sel-chip em {
  font-style: normal;
  font-size: 10px;
  color: var(--muted);
  white-space: nowrap;
}

.sel-chip b {
  font-size: 16px;
  font-weight: 700;
  color: var(--brand-dark);
  letter-spacing: 0.02em;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.kpi-gear {
  position: absolute;
  top: 6px;
  right: 6px;
  display: inline-grid;
  place-items: center;
  width: 26px;
  height: 26px;
  padding: 0;
  border: 1px solid var(--brand);
  border-radius: 6px;
  background: var(--brand);
  color: var(--text-on-brand);
  cursor: pointer;
  box-shadow: 0 2px 8px color-mix(in srgb, var(--brand) 35%, transparent);
  transition: filter 0.15s, box-shadow 0.15s;
}

.kpi-gear:hover {
  filter: brightness(1.1);
  box-shadow: 0 3px 12px color-mix(in srgb, var(--brand) 50%, transparent);
}

.kpi-gear svg {
  width: 15px;
  height: 15px;
}

.kpi-action {
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.kpi-action:hover {
  border-color: var(--brand);
  box-shadow: 0 4px 16px rgba(13, 111, 150, 0.16);
}

.kpi-label {
  color: var(--muted);
  font-size: 11.5px;
  letter-spacing: 0.03em;
}

.kpi-value {
  margin-top: 3px;
  font-size: 22px;
  font-weight: 700;
  color: var(--brand-dark);
  line-height: 1.1;
}

.kpi-value.ok { color: var(--ok); }
.kpi-value.warn { color: var(--warn); }
.kpi-value.danger { color: var(--danger); }

.kpi-extra {
  margin-top: 2px;
  color: var(--muted);
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.situation-grid {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(620px, 1fr);
  grid-template-rows: auto minmax(0, 1fr);
  grid-template-areas:
    "map channel"
    "event terminal";
  gap: 12px 14px;
  align-items: stretch;
}

.main-col,
.side-col {
  display: contents;
}

.beam-setting {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.beam-setting-head {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.beam-setting-head strong {
  font-size: 13px;
  color: var(--text);
}

.beam-setting-head span {
  color: var(--muted);
  font-size: 11px;
  line-height: 1.5;
}

.beam-setting-fields {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.beam-setting-field {
  display: grid;
  grid-template-columns: 70px minmax(0, 1fr);
  align-items: center;
  gap: 8px;
}

.beam-field-label {
  color: var(--muted);
  font-size: 12px;
  text-align: right;
  white-space: nowrap;
}

.beam-setting-field :deep(.el-select) {
  width: 100%;
  min-width: 0;
}

.beam-setting-foot {
  padding-top: 9px;
  border-top: 1px dashed var(--border);
  color: var(--muted);
  font-size: 11px;
  line-height: 1.5;
}

:global(.beam-setting-popper.el-popover) {
  padding: 14px;
}

.map-card {
  grid-area: map;
  display: flex;
  flex-direction: column;
  min-height: 0;
  margin-bottom: 0;
  padding: 0;
  overflow: hidden;
}

.module-head {
  position: relative;
  flex: 0 0 42px;
  height: 42px;
  min-height: 42px;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 0 12px 0 15px;
  background: var(--panel-header-bg);
  border-bottom: 1px solid var(--panel-header-line);
  color: var(--panel-header-text);
}

.module-head::before {
  content: "";
  position: absolute;
  inset: 0 auto 0 0;
  width: 3px;
  background: var(--brand);
}

.module-tag {
  flex: none;
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--panel-soft);
  color: var(--brand);
}

.module-tag svg {
  display: block;
}

.module-head h3 {
  margin: 0;
  color: var(--panel-header-text);
  font-size: 0.95rem;
  font-weight: 700;
  letter-spacing: 0.04em;
  text-shadow: var(--title-glow);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.module-head > .sub {
  margin-left: auto;
  flex: none;
  color: var(--panel-header-text);
  opacity: 0.72;
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.module-head > .sub .stream-ok,
.module-head > .sub .stream-warn {
  opacity: 1;
}

.map-tools {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
}

.map-action {
  display: inline-grid;
  place-items: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: 1px solid var(--border);
  border-radius: 4px;
  background: var(--panel);
  color: var(--muted);
  cursor: pointer;
}

.map-action:hover {
  border-color: var(--brand);
  color: var(--brand-dark);
  background: var(--brand-soft);
}

.map-box {
  flex: 1 1 auto;
  height: auto;
  min-height: 200px;
  margin: 10px 12px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
  background: #e9edf4;
}

.map-box :deep(.ol-map-widget) {
  height: 100%;
}

.map-state {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--muted);
  font-size: 12px;
}

.side-card {
  margin-bottom: 0;
}

.channel-panel {
  grid-area: channel;
  flex: none;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
}

.channel-body {
  flex: none;
  display: flex;
  flex-direction: column;
  padding: 8px 12px 10px;
}

.terminal-panel {
  grid-area: terminal;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
}

.terminal-body {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 8px 12px;
  overflow: hidden;
}

.terminal-list {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  grid-auto-rows: minmax(0, 1fr);
  gap: 8px;
  overflow: hidden;
}

.terminal-row {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
  min-width: 0;
  min-height: 0;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--panel-soft);
  text-align: left;
  font: inherit;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s, box-shadow 0.15s;
}

.terminal-row:hover {
  border-color: var(--brand);
  box-shadow: 0 2px 10px color-mix(in srgb, var(--brand) 14%, transparent);
}

.terminal-row.is-simulated {
  cursor: default;
}

.terminal-row.is-simulated:hover {
  border-color: var(--border);
  box-shadow: none;
}

.terminal-row.is-online {
  border-color: color-mix(in srgb, var(--ok) 45%, var(--border));
  border-left: 3px solid var(--ok);
  background: color-mix(in srgb, var(--ok) 15%, var(--panel));
}

.terminal-row.is-offline {
  border-left: 3px solid var(--muted);
}

.terminal-row.is-unregistered {
  border-left: 3px solid var(--border);
}

.term-head {
  flex: none;
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.term-dot {
  flex: none;
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: var(--muted);
}

.terminal-row.is-online .term-dot {
  background: var(--ok);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--ok) 22%, transparent);
}

.term-account {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.terminal-row.is-online .term-account {
  color: var(--ok);
}

.term-badge {
  flex: none;
  padding: 1px 8px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--panel);
  font-size: 11px;
  color: var(--muted);
  white-space: nowrap;
}

.terminal-row.is-online .term-badge {
  color: var(--text-on-brand);
  background: var(--ok);
  border-color: var(--ok);
  font-weight: 600;
}

.term-grid {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-content: center;
  gap: 6px 12px;
  padding: 7px 10px;
  border: 1px solid var(--border-soft, var(--border));
  border-radius: 6px;
  background: color-mix(in srgb, var(--panel) 65%, transparent);
}

.term-field {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.term-field em {
  font-style: normal;
  font-size: 10px;
  color: var(--muted);
  line-height: 1.2;
}

.term-field b {
  font-size: 12px;
  font-weight: 600;
  color: var(--text);
  line-height: 1.3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-variant-numeric: tabular-nums;
}

.term-field b.term-time {
  font-size: 10.5px;
  font-weight: 500;
}

.term-foot {
  flex: none;
  font-size: 10.5px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.event-panel {
  grid-area: event;
  min-height: 0;
  display: flex;
  flex-direction: column;
  margin-bottom: 0;
  padding: 0;
  overflow: hidden;
}

.event-body {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 8px 14px 10px;
  overflow: hidden;
}

.event-panel .event-list {
  flex: 1 1 auto;
  min-height: 0;
  max-height: none;
  overflow-y: auto;
}

.event-panel .event-row {
  padding: 7px 2px;
  border-bottom-color: var(--border);
  font-size: 12px;
}

.event-panel .event-title,
.event-panel .event-detail {
  font-size: 12px;
}

.link-btn {
  border: 0;
  background: transparent;
  padding: 0;
  color: var(--brand-dark);
  font-size: 12px;
  cursor: pointer;
}

.link-btn:hover {
  text-decoration: underline;
}

.channel-guide {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.guide-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 10px;
  color: var(--panel-header-text);
  white-space: nowrap;
}

.guide-item b {
  color: var(--panel-header-text);
  font-weight: 600;
}

.link-group {
  flex: none;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.link-group--rx {
  margin-top: 5px;
  padding-top: 5px;
  border-top: 1px dashed var(--border);
}

.link-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 24px;
  height: 16px;
  padding: 0 4px;
  border-radius: 4px;
  font-size: 9.5px;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.link-badge.is-rx {
  color: var(--brand-dark);
  background: color-mix(in srgb, var(--brand) 14%, var(--panel));
  border: 1px solid color-mix(in srgb, var(--brand) 35%, var(--panel));
}

.link-badge.is-tx {
  color: var(--warn);
  background: color-mix(in srgb, var(--warn) 14%, var(--panel));
  border: 1px solid color-mix(in srgb, var(--warn) 35%, var(--panel));
}

.link-list {
  flex: none;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.link-bar {
  flex: none;
  display: grid;
  grid-template-columns: 56px minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  min-height: 36px;
  min-width: 0;
  padding: 4px 10px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--panel-soft);
  text-align: left;
  font: inherit;
  cursor: default;
  transition: border-color 0.15s, background 0.15s;
}

.link-bar.is-rx {
  border-left: 3px solid var(--brand);
}

.link-bar.is-tx {
  border-left: 3px solid var(--warn);
}

.link-bar.is-rx.is-free {
  background: color-mix(in srgb, var(--brand) 5%, var(--panel));
}

.link-bar.is-tx.is-free {
  background: color-mix(in srgb, var(--warn) 5%, var(--panel));
}

.link-bar.is-occupied {
  background: color-mix(in srgb, var(--brand) 11%, var(--panel));
  border-color: color-mix(in srgb, var(--brand) 35%, var(--panel));
}

.link-bar.is-voice {
  background: color-mix(in srgb, var(--warn) 13%, var(--panel));
  border-color: color-mix(in srgb, var(--warn) 45%, var(--panel));
}

.link-bar.is-data {
  background: color-mix(in srgb, var(--ok) 12%, var(--panel));
  border-color: color-mix(in srgb, var(--ok) 42%, var(--panel));
}

/* 接收 3 路统一样式，不随空闲/占用状态变化 */
.link-bar.is-rx,
.link-bar.is-rx.is-free,
.link-bar.is-rx.is-occupied,
.link-bar.is-rx.is-voice,
.link-bar.is-rx.is-data {
  background: var(--panel-soft);
  border-color: var(--border);
  border-left-color: var(--brand);
}

.ch-no {
  font-weight: 700;
  font-size: 13px;
  letter-spacing: 0.03em;
  color: var(--text);
  font-variant-numeric: tabular-nums;
}

.ch-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  align-items: center;
  min-width: 0;
}

.ch-metrics--tx {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.ch-metrics--tx .ch-metric {
  padding: 0 6px;
}

.ch-metrics--rx {
  grid-template-columns: repeat(6, minmax(0, 1fr));
}

.ch-metrics--rx .ch-metric {
  padding: 0 4px;
}

.ch-metrics--rx .ch-metric b {
  font-size: 10.5px;
  line-height: 1.4;
}

.ch-metric {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  padding: 0 8px;
  border-left: 1px dashed var(--border);
}

.ch-metric:first-child {
  padding-left: 0;
  border-left: 0;
}

.ch-metric:last-child {
  padding-right: 0;
}

.ch-metric em {
  font-style: normal;
  font-size: 9.5px;
  color: var(--muted);
  line-height: 1.2;
}

.ch-metric b {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  line-height: 1.25;
}

.empty-line {
  padding: 10px 2px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.7;
}

.alarm-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 230px;
  overflow-y: auto;
}

.alarm-row {
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-left: 3px solid var(--muted);
  border-radius: 4px;
  background: var(--panel-soft);
  font-size: 12px;
}

.alarm-row.sev-critical { border-left-color: var(--danger); }
.alarm-row.sev-warning { border-left-color: var(--warn); }

.alarm-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.alarm-detail {
  margin-top: 4px;
  color: var(--text);
  line-height: 1.55;
}

.alarm-meta {
  margin-top: 4px;
  color: var(--muted);
  font-size: 11px;
}

.event-list {
  list-style: none;
  margin: 0;
  padding: 0;
  max-height: 76px;
  overflow-y: auto;
}

.event-row {
  padding: 5px 2px;
  border-bottom: 1px solid #edf2f6;
  font-size: 11px;
}

.event-row:last-child {
  border-bottom: 0;
}

.event-top {
  display: flex;
  align-items: center;
  gap: 6px;
}

.event-top .el-tag {
  flex: none;
}

.event-time {
  margin-left: auto;
  color: var(--muted);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.event-account {
  color: var(--brand-dark);
  font-weight: 600;
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.event-body-row {
  display: flex;
  align-items: baseline;
  gap: 6px;
  margin-top: 2px;
  min-width: 0;
}

.event-title {
  flex: none;
  color: var(--text);
  font-size: 11px;
}

.event-detail {
  color: var(--muted);
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.stream-ok { color: var(--ok); }
.stream-warn { color: var(--warn); }

.map-card:fullscreen {
  width: 100vw;
  height: 100vh;
  margin: 0;
  border: 0;
  border-radius: 0;
  background: var(--panel);
  display: flex;
  flex-direction: column;
}

.map-card:fullscreen .map-box {
  flex: 1;
  height: auto;
  margin: 10px 12px 12px;
}

@media (max-width: 1280px) {
  .situation-panel { height: auto; min-height: 0; }
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .situation-grid {
    grid-template-columns: 1fr;
    grid-template-rows: none;
    grid-template-areas: "map" "channel" "event" "terminal";
    flex: none;
  }
  .map-card { min-height: 360px; }
  .channel-panel { min-height: 0; }
  .event-panel { min-height: 220px; }
  .terminal-panel { min-height: 220px; }
  .event-panel .event-list { flex: none; max-height: 200px; }
}

@media (max-width: 900px) {
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .link-bar { grid-template-columns: 52px minmax(0, 1fr); gap: 6px; padding: 4px 8px; }
  .ch-metric { padding: 0 6px; }
  .terminal-list { grid-template-columns: 1fr; grid-auto-rows: minmax(150px, auto); }
}
</style>
