<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { api } from '../api/client'
import { streamState } from '../composables/useConsoleStream'
import { formatTime, mapSatelliteName, TIMELINE_KIND } from '../utils/format'
import {
  resolveRegisteredAt,
  terminalIdentity,
  terminalIp,
  terminalNetworkVersion,
  terminalSignal
} from '../utils/terminalProfile'
import DownlinkDialog from './DownlinkDialog.vue'

const props = defineProps({
  account: { type: String, default: '' }
})
const emit = defineEmits(['update:account', 'changed'])

const data = ref(null)
const registrations = ref([])
const loading = ref(false)
const error = ref('')
const downlinkOpen = ref(false)
// 下发对象固定为当前打开的终端，不可修改
const downlinkTarget = computed(() => props.account || '')
const downlinkAction = ref('call')
let debounceTimer = null
let fallbackTimer = null

const visible = computed({
  get: () => !!props.account,
  set: (value) => {
    if (!value) emit('update:account', '')
  }
})

const terminal = computed(() => data.value?.terminal || null)
const activeCall = computed(() => data.value?.activeCall || null)
const activeData = computed(() => data.value?.activeData || null)
const timeline = computed(() =>
  (data.value?.timeline || [])
    .filter((item) => item.kind !== 'balance')
    .filter((item) => !/额度|余额|计费|充值/.test(`${item.title || ''}${item.detail || ''}`))
)

const terminalProfile = computed(() => {
  const item = terminal.value || {}
  const identity = terminalIdentity(item)
  return {
    imei: identity.imei,
    imsi: identity.imsi,
    ip: terminalIp(item),
    networkVersion: terminalNetworkVersion(item),
    signal: terminalSignal(item)
  }
})

const registeredAtText = computed(() => {
  const time = resolveRegisteredAt(terminal.value, registrations.value)
  return time ? formatTime(time) : '—'
})

// 通话中占用窄点波束 84，其余时间位于区域波束 241 范围内
const currentBeamText = computed(() => {
  if (!terminal.value?.registered) return '—'
  return activeCall.value ? '窄点波束 84' : '区域波束 241'
})

const activityText = computed(() => {
  if (activeCall.value) {
    const direction = activeCall.value.direction === 'OUTBOUND' ? '终端呼出' : '基站呼入'
    return `通话中（${direction} · 对端 ${activeCall.value.peer} · ${activeCall.value.status}）`
  }
  if (activeData.value) {
    return `数据连接中（${activeData.value.rateKbps} kbps · 会话 #${activeData.value.id}）`
  }
  return terminal.value?.registered ? '空闲（无进行中业务）' : '未注册'
})

async function load() {
  const account = props.account
  if (!account) return
  loading.value = true
  try {
    const [result, regList] = await Promise.all([
      api.timeline(account),
      api.registrations().catch(() => [])
    ])
    if (props.account === account) {
      data.value = result
      registrations.value = Array.isArray(regList) ? regList : []
      error.value = ''
    }
  } catch (e) {
    error.value = e.message || '加载终端详情失败'
  } finally {
    loading.value = false
  }
}

watch(
  () => props.account,
  (account) => {
    data.value = null
    registrations.value = []
    error.value = ''
    downlinkOpen.value = false
    downlinkAction.value = 'call'
    if (account) load()
  },
  { immediate: true }
)

watch(
  () => streamState.version,
  () => {
    if (!props.account) return
    if (debounceTimer) clearTimeout(debounceTimer)
    debounceTimer = setTimeout(() => {
      debounceTimer = null
      if (props.account) load()
    }, 350)
  }
)

fallbackTimer = setInterval(() => {
  if (props.account) load()
}, 30000)

onBeforeUnmount(() => {
  if (debounceTimer) clearTimeout(debounceTimer)
  if (fallbackTimer) clearInterval(fallbackTimer)
})

function openDownlink(action = 'call') {
  if (!downlinkTarget.value) return
  downlinkAction.value = action
  downlinkOpen.value = true
}


async function handleDownlinkSuccess() {
  await load()
  emit('changed')
}
</script>

<template>
  <el-drawer v-model="visible" size="560px" :title="`终端详情 · ${account}`" destroy-on-close>
    <div v-if="error" class="drawer-alert">
      <el-alert :title="error" type="error" :closable="false" show-icon />
      <el-button size="small" @click="load">重试</el-button>
    </div>

    <template v-if="data">
      <div class="detail-head">
        <div class="detail-account">
          <strong>{{ terminal.account }}</strong>
          <el-tag :type="terminal.online ? 'success' : 'info'" size="small">{{ terminal.online ? '在线' : '离线' }}</el-tag>
          <el-tag :type="terminal.registered ? 'success' : 'warning'" size="small">
            {{ terminal.registered ? '已注册' : '未注册' }}
          </el-tag>
        </div>
        <div class="detail-activity">{{ activityText }}</div>
        <div class="downlink-bar">
          <el-button
            size="small"
            type="primary"
            plain
            :disabled="!downlinkTarget"
            @click="openDownlink('call')"
          >模拟通话</el-button>
          <el-button
            size="small"
            type="primary"
            plain
            :disabled="!downlinkTarget"
            @click="openDownlink('sms')"
          >模拟短信</el-button>
        </div>

      </div>

      <el-descriptions :column="2" size="small" border class="detail-desc">
        <el-descriptions-item label="IMEI">{{ terminalProfile.imei }}</el-descriptions-item>
        <el-descriptions-item label="IMSI">{{ terminalProfile.imsi }}</el-descriptions-item>
        <el-descriptions-item label="终端IP">{{ terminalProfile.ip }}</el-descriptions-item>
        <el-descriptions-item label="网络版本">{{ terminalProfile.networkVersion }}</el-descriptions-item>
        <el-descriptions-item label="注册状态">{{ terminal.registered ? '已注册' : '未注册' }}</el-descriptions-item>
        <el-descriptions-item label="信号强度">{{ terminalProfile.signal }}</el-descriptions-item>
        <el-descriptions-item label="当前波束">{{ currentBeamText }}</el-descriptions-item>
        <el-descriptions-item label="注册时间">{{ registeredAtText }}</el-descriptions-item>
        <el-descriptions-item label="经度">{{ terminal.longitude ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="纬度">{{ terminal.latitude ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="所在卫星">{{ mapSatelliteName(terminal.mapSatelliteId) }}</el-descriptions-item>
        <el-descriptions-item label="注册资源">
          {{ terminal.satelliteId || '—' }} · {{ terminal.spotBeamId || '—' }} ·
          {{ terminal.channelNo ? 'CH' + String(terminal.channelNo).padStart(2, '0') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="最后活跃">{{ formatTime(terminal.lastSeen) }}</el-descriptions-item>
        <el-descriptions-item label="建档时间">{{ formatTime(terminal.createdAt) }}</el-descriptions-item>
      </el-descriptions>

      <div class="timeline-head">
        <strong>终端时间线</strong>
        <span class="muted">共 {{ timeline.length }} 条，按时间倒序</span>
        <el-button size="small" text @click="load">刷新</el-button>
      </div>
      <div v-if="loading && !timeline.length" class="timeline-empty">正在加载终端时间线…</div>
      <div v-else-if="!timeline.length" class="timeline-empty">暂无该终端的业务记录</div>
      <ul v-else class="timeline-list">
        <li v-for="(item, index) in timeline" :key="`${item.kind}-${item.time}-${index}`" class="timeline-item">
          <span
            class="timeline-dot"
            :style="{ background: (TIMELINE_KIND[item.kind] || {}).color || '#0d6f96' }"
          ></span>
          <div class="timeline-body">
            <div class="timeline-top">
              <span class="timeline-kind">{{ (TIMELINE_KIND[item.kind] || {}).label || item.kind }}</span>
              <span class="timeline-title">{{ item.title }}</span>
              <span class="timeline-time">{{ formatTime(item.time) }}</span>
            </div>
            <div class="timeline-detail">{{ item.detail || '—' }}</div>
          </div>
        </li>
      </ul>
    </template>
    <div v-else-if="loading" class="timeline-empty">正在加载终端详情…</div>
  </el-drawer>

  <DownlinkDialog
    v-model="downlinkOpen"
    :default-account="downlinkTarget"
    :default-action="downlinkAction"
    lock-account
    @success="handleDownlinkSuccess"
  />
</template>

<style scoped>
:global(.el-drawer__header) {
  margin-bottom: 0;
  padding: 16px 20px 12px;
  border-bottom: 1px solid var(--border-soft);
  color: var(--text);
}

:global(.el-drawer__title) {
  font-size: 16px;
  font-weight: 700;
  color: var(--text);
}

:global(.el-drawer__close-btn) {
  color: var(--muted);
}

:global(.el-drawer__body) {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  padding: 14px 20px 0;
}

.drawer-alert,
.detail-head,
.detail-desc,
.timeline-head {
  flex: none;
}

.drawer-alert {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.detail-head {
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--border);
}

.detail-account {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  color: var(--text);
}

.detail-activity {
  margin-top: 8px;
  color: var(--brand-dark);
  font-size: 12px;
  font-weight: 600;
}

.downlink-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--panel-soft);
}

.detail-desc {
  margin-bottom: 14px;
}

.timeline-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
  font-size: 13px;
}

.timeline-head .muted {
  margin-right: auto;
}

.timeline-empty {
  flex: 1 1 auto;
  min-height: 0;
  padding: 26px 10px;
  text-align: center;
  color: var(--muted);
  font-size: 12px;
  overflow: auto;
}

.timeline-list {
  flex: 1 1 0;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  list-style: none;
  margin: 0;
  padding: 0 4px 18px 0;
}

.timeline-item {
  display: flex;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px solid var(--border-soft);
}

.timeline-item:last-child {
  border-bottom: 0;
}

.timeline-dot {
  flex: 0 0 8px;
  width: 8px;
  height: 8px;
  margin-top: 2px;
  border-radius: 50%;
}

.timeline-body {
  flex: 1;
  min-width: 0;
}

.timeline-top {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}

.timeline-kind {
  flex: none;
  padding: 0 5px;
  line-height: 18px;
  border: 1px solid var(--border);
  border-radius: 3px;
  color: var(--muted);
  font-size: 10px;
}

.timeline-title {
  color: var(--text);
  font-weight: 600;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.timeline-time {
  margin-left: auto;
  flex: none;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.timeline-detail {
  margin-top: 3px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.55;
  word-break: break-word;
}
</style>
