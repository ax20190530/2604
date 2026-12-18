<template>
  <section class="panel map-panel" ref="panelRef">
    <header class="panel-header">
      <span class="panel-title">卫星覆盖与终端位置</span>
      <span class="panel-tools">
        <span
          class="pill"
          :class="[selectedBeam ? 'pill--blue' : '', selectable ? '' : 'pill--locked']"
          :title="pillTitle"
        >{{ selectedText }}</span>
        <button
          class="panel-action"
          type="button"
          :title="isFullscreen ? '退出全屏（Esc）' : '地图全屏'"
          :aria-label="isFullscreen ? '退出地图全屏' : '地图全屏'"
          @click="toggleFullscreen"
        >
          <svg v-if="!isFullscreen" width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
            <path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5" />
          </svg>
          <svg v-else width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
            <path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5" />
          </svg>
        </button>
      </span>
    </header>
    <div class="map-placeholder has-map">
      <OpenLayersMap
        v-if="!mapLoading && !mapError"
        :satelliteList="satellites"
        :spotBeamDataB="spotBeamDataB"
        :spotBeamDataG="spotBeamDataG"
        :location="device || {}"
        :selectable="selectable"
        @beam-click="handleSelectBeam"
        @satellite-click="handleSelectSatellite"
      />
      <div v-else class="map-state">
        <span v-if="mapLoading" class="map-state-ring" aria-hidden="true"></span>
        <span class="map-state-text">{{ mapLoading ? '正在加载卫星与波束数据…' : mapError }}</span>
        <button v-if="!mapLoading" class="map-state-retry" type="button" @click="loadMapData">重试</button>
      </div>
    </div>
  </section>
</template>
<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import OpenLayersMap from '@/components/map-widget/OpenLayersMap.vue'
import { getMapOverview } from '@/api/client'
import { terminal } from '@/stores/terminal'

/* ---------------- 地图数据：全部来自后台 GET /api/map/overview ---------------- */
const satellites = ref([])
const spotBeamDataB = ref([])
const spotBeamDataG = ref([])
const device = ref(null)
const mapLoading = ref(true)
const mapError = ref('')

async function loadMapData() {
  mapLoading.value = true
  mapError.value = ''
  try {
    const data = await getMapOverview()
    satellites.value = data?.satellites || []
    spotBeamDataB.value = data?.spotBeamsB || []
    spotBeamDataG.value = data?.spotBeamsG || []
    device.value = data?.device || null
  } catch (error) {
    mapError.value = error?.message || '地图数据加载失败，请重试'
  } finally {
    mapLoading.value = false
  }
}

onMounted(loadMapData)

/* ---------------- 地图全屏 ---------------- */
const panelRef = ref(null)
const isFullscreen = ref(false)

async function toggleFullscreen() {
  const element = panelRef.value
  if (!element) return
  try {
    if (document.fullscreenElement === element) {
      await document.exitFullscreen()
      return
    }
    const request = element.requestFullscreen || element.webkitRequestFullscreen
    if (request) await request.call(element)
  } catch (error) {
    /* 浏览器策略拒绝时静默忽略，不打断地图操作 */
  }
}

/* Esc 退出、系统切换全屏都会触发，以 fullscreenchange 为唯一状态源 */
function syncFullscreen() {
  isFullscreen.value = document.fullscreenElement === panelRef.value
}

onMounted(() => document.addEventListener('fullscreenchange', syncFullscreen))
onBeforeUnmount(() => document.removeEventListener('fullscreenchange', syncFullscreen))

/* ---------------- 卫星 / 波束选择 ---------------- */
const selectedBeam = ref(null)
const pickedSatelliteId = ref(null)

// 网络注册完成（状态为 ready）后锁定卫星 / 波束选择：波束由注册结果确定，不允许再改
const selectable = computed(() => terminal.registration !== 'ready')

// 未点击卫星时默认跟随终端位置里的卫星（当前是 4-F2）
const activeSatelliteId = computed(() => pickedSatelliteId.value ?? device.value?.satelliteId ?? null)

const currentSatellite = computed(
  () => satellites.value.find((item) => (item.satelliteId ?? item.id) === activeSatelliteId.value) || null
)

// 胶囊展示"当前卫星 + 当前波束"；组件内约定 beamType 1 = 区域波束（宽点），2 = 窄点波束
const selectedText = computed(() => {
  const satName = currentSatellite.value?.name
  if (!selectedBeam.value) return satName ? `${satName} · 未选波束` : '未选波束'
  const type = selectedBeam.value.beamType === 1 ? '区域波束' : '窄点波束'
  const beamText = `${type} #${selectedBeam.value.spotBeamId}`
  return satName ? `${satName} · ${beamText}` : beamText
})

// 锁定后胶囊加提示，说明当前卫星 / 波束已由网络注册确定
const pillTitle = computed(() =>
  selectable.value ? selectedText.value : `${selectedText.value}（已注册，卫星与波束已锁定）`
)

function handleSelectBeam(beam) {
  selectedBeam.value = beam
}

function handleSelectSatellite(satellite) {
  selectedBeam.value = null
  pickedSatelliteId.value = satellite?.satelliteId ?? satellite?.id ?? null
}

// 同步地图选择到全局状态（卫星 / 波束 → 网络注册面板）
watch(
  [currentSatellite, selectedBeam],
  ([satellite, beam]) => {
    terminal.mapSelection.satelliteId = satellite?.satelliteId ?? satellite?.id ?? null
    terminal.mapSelection.satelliteName = satellite?.name || ''
    terminal.mapSelection.beamType = beam?.beamType ?? null
    terminal.mapSelection.spotBeamId = beam?.spotBeamId ?? null
  },
  { immediate: true }
)
</script>

<style scoped>
/* 卫星名 + 波束信息较长，标题栏内单行省略，hover 用 title 看全量 */
.panel-tools .pill {
  display: inline-block;
  max-width: 320px;
  line-height: 20px;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 已注册后卫星 / 波束锁定，胶囊弱化显示 */
.panel-tools .pill--locked {
  opacity: 0.72;
}

/* 地图数据加载 / 失败提示 */
.map-state {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--text-muted);
}

.map-state-ring {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: 2px solid var(--border-color);
  border-top-color: var(--brand-color);
  animation: map-state-spin 0.9s linear infinite;
}

.map-state-text {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.06em;
}

.map-state-retry {
  height: 24px;
  padding: 0 12px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-sm);
  background: var(--panel-bg);
  color: var(--brand-color);
  font-size: 12px;
}

.map-state-retry:hover {
  border-color: var(--brand-color);
}

@keyframes map-state-spin {
  to {
    transform: rotate(360deg);
  }
}

/* ---------------- 全屏按钮与全屏态 ---------------- */
.panel-action {
  display: inline-grid;
  place-items: center;
  width: 22px;
  height: 22px;
  padding: 0;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-sub);
  cursor: pointer;
  transition: color 0.16s ease, background-color 0.16s ease, border-color 0.16s ease;
}

.panel-action:hover {
  color: var(--brand-color);
  background: var(--brand-soft);
  border-color: var(--border-color);
}

.map-panel:fullscreen {
  width: 100vw;
  height: 100vh;
  border: 0;
  border-radius: 0;
  background: var(--card-bg-color);
}

.map-panel:fullscreen .map-placeholder {
  flex: 1;
  min-height: 0;
  margin: 0;
  border: 0;
  border-radius: 0;
}

.map-panel:-webkit-full-screen {
  width: 100%;
  height: 100%;
  border: 0;
  border-radius: 0;
}

.map-panel:-webkit-full-screen .map-placeholder {
  flex: 1;
  min-height: 0;
  margin: 0;
  border: 0;
  border-radius: 0;
}
</style>
