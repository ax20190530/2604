<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import AppDialog from './AppDialog.vue'
import SpectrumViewer from './spectrum/SpectrumViewer.vue'
import { terminal, closeDialog } from '../stores/terminal'

const open = computed({
  get: () => terminal.dialog.type === 'spectrum',
  set: (value) => {
    if (!value) closeDialog()
  }
})

/* 1530.000–1540.000 MHz，步进 25 kHz，共 401 个采样点 */
const CENTER_MHZ = 1535
const SPAN_MHZ = 10
const STEP_KHZ = 25
const POINTS = Math.round((SPAN_MHZ * 1000) / STEP_KHZ) + 1

const options = {
  frequencyKHz: Array.from({ length: POINTS }, (_, index) => (CENTER_MHZ - SPAN_MHZ / 2) * 1000 + index * STEP_KHZ),
  levelRange: [-110, -30],
  fps: 5
}

const viewer = ref(null)
let sequence = 0
let timer = null

/** 演示数据：三条窄带载波 + 一条宽带包络，叠加噪声与缓慢漂移 */
function pushFrame() {
  if (!viewer.value) return
  const time = Date.now() / 1000
  const amplitudes = new Float64Array(POINTS)
  for (let index = 0; index < POINTS; index += 1) {
    const noise = (Math.random() - 0.5) * 4
    const carrier1 = 34 * Math.exp(-((index - 120) ** 2) / 90)
    const carrier2 = 26 * Math.exp(-((index - 210) ** 2) / 140)
    const carrier3 = 18 * Math.exp(-((index - 300) ** 2) / 60)
    const drift = 2.2 * Math.sin(time * 0.7 + index * 0.05)
    amplitudes[index] = -96 + noise + drift + carrier1 + carrier2 + carrier3
  }
  try {
    viewer.value.pushFrame({ sequence: (sequence += 1), timestampMs: Date.now(), amplitudes })
  } catch (error) {
    /* 图表尚未就绪时跳过本帧 */
  }
}

function start() {
  stop()
  timer = setInterval(pushFrame, 200)
}

function stop() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

watch(
  open,
  (visible) => {
    if (visible) start()
    else stop()
  },
  { immediate: true }
)

onBeforeUnmount(stop)

/* ---------------- 频谱放大：把画布容器切到全屏 ---------------- */
const canvasRef = ref(null)
const isZoomed = ref(false)

async function toggleZoom() {
  const element = canvasRef.value
  if (!element) return
  try {
    if (document.fullscreenElement === element) {
      await document.exitFullscreen()
      return
    }
    const request = element.requestFullscreen || element.webkitRequestFullscreen
    if (request) await request.call(element)
  } catch (error) {
    /* 浏览器策略拒绝时静默忽略，不影响频谱刷新 */
  }
}

/* Esc 退出、系统切换全屏都会触发，以 fullscreenchange 为唯一状态源 */
function syncZoom() {
  isZoomed.value = document.fullscreenElement === canvasRef.value
}

onMounted(() => document.addEventListener('fullscreenchange', syncZoom))
onBeforeUnmount(() => document.removeEventListener('fullscreenchange', syncZoom))

/* 弹窗关闭时若仍处于放大态，一并退出全屏，避免留下不可见的全屏画布 */
watch(open, (visible) => {
  if (!visible && document.fullscreenElement === canvasRef.value) {
    document.exitFullscreen?.()
  }
})

const summary = [
  ['中心频率', `${CENTER_MHZ.toFixed(3)} MHz`],
  ['扫描带宽', `${SPAN_MHZ.toFixed(1)} MHz`],
  ['分辨率', `${STEP_KHZ} kHz`],
  ['幅度范围', '−110 ~ −30 dBm']
]
</script>

<template>
  <AppDialog v-model="open" title="频谱图 · 卫星信号接收链路" width="min(1080px, 96vw)">
    <div class="spectrum-meta">
      <span v-for="[label, value] in summary" :key="label" class="spectrum-meta-item">
        {{ label }}
        <b>{{ value }}</b>
      </span>
      <span class="spectrum-live"><i aria-hidden="true"></i> 实时</span>
    </div>

    <div ref="canvasRef" class="spectrum-canvas">
      <SpectrumViewer ref="viewer" :options="options" :initial-water-visible="true" height="100%">
        <template #channel>
          <button
            class="spectrum-zoom"
            type="button"
            :title="isZoomed ? '退出放大（Esc）' : '放大频谱图'"
            :aria-label="isZoomed ? '退出频谱放大' : '放大频谱图'"
            @click="toggleZoom"
          >
            <svg v-if="!isZoomed" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
              <path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5" />
            </svg>
            <svg v-else width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
              <path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5" />
            </svg>
            <span>{{ isZoomed ? '退出放大' : '放大' }}</span>
          </button>
        </template>
      </SpectrumViewer>
    </div>
  </AppDialog>
</template>

<style scoped>
.spectrum-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 18px;
  margin-bottom: 10px;
  font-size: 11px;
  color: var(--text-muted);
}

.spectrum-meta-item b {
  margin-left: 4px;
  font-family: var(--font-mono);
  font-weight: 600;
  color: var(--text-main);
}

.spectrum-live {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-left: auto;
  padding: 1px 8px;
  border: 1px solid var(--border-color);
  border-radius: 999px;
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.08em;
  color: var(--status-success);
}

.spectrum-live i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
  box-shadow: 0 0 6px currentColor;
  animation: spectrum-blink 1.6s ease-in-out infinite;
}

.spectrum-canvas {
  height: 420px;
  padding: 6px;
  border: 1px solid var(--border-soft);
  border-radius: var(--radius);
  background: var(--input-bg);
  overflow: hidden;
}

/* 放大按钮放在频谱工具栏内，进入全屏后仍然可见可点 */
.spectrum-zoom {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 7px 12px;
  border: 1px solid var(--spectrum-btn-border, var(--border-color));
  border-radius: 5px;
  background: var(--spectrum-btn-bg, var(--panel-bg));
  color: var(--spectrum-btn-text, var(--text-main));
  font-size: 12px;
  line-height: 1;
  transition: border-color 0.16s ease, color 0.16s ease;
}

.spectrum-zoom:hover {
  border-color: var(--spectrum-selection-stroke, var(--brand-color));
  color: var(--spectrum-selection-stroke, var(--brand-color));
}

/* 全屏放大态：画布铺满视口，去掉弹窗内的边框与留白 */
.spectrum-canvas:fullscreen {
  width: 100vw;
  height: 100vh;
  padding: 0;
  border: 0;
  border-radius: 0;
  background: var(--card-bg-color);
}

.spectrum-canvas:-webkit-full-screen {
  width: 100%;
  height: 100%;
  padding: 0;
  border: 0;
  border-radius: 0;
  background: var(--card-bg-color);
}

@keyframes spectrum-blink {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.25;
  }
}

@media (prefers-reduced-motion: reduce) {
  .spectrum-live i {
    animation: none;
  }
}
</style>
