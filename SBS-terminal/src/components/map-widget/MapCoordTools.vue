<template>
  <div class="coord-tools">
    <!-- 鼠标实时经纬度（仅坐标拾取模式） -->
    <div
      v-show="hover.visible"
      class="hover-coord"
      :class="{ 'flip-x': hover.flipX }"
      :style="{ left: `${hover.x}px`, top: `${hover.y}px` }"
    >
      <span class="hover-value">{{ hoverText }}</span>
      <em>鼠标位置</em>
      <i>点击拾取此点</i>
    </div>

    <!-- 功能切换（三态互斥） -->
    <div class="tool-bar">
      <button type="button" class="tool-btn" :class="{ active: measureActive }" title="测距" @click="toggleMeasure">
        <i class="tool-dot measure" />测距
      </button>
      <button type="button" class="tool-btn" :class="{ active: pickActive }" title="坐标拾取" @click="togglePick">
        <i class="tool-dot pick" />坐标拾取
      </button>
    </div>

    <!-- 测距面板 -->
    <div v-if="measurePanelVisible" class="tool-panel">
      <div class="panel-head">
        <span class="panel-title">测距</span>
        <span class="panel-total">{{ totalText }}</span>
      </div>

      <div class="segment-list">
        <p v-if="segments.length === 0" class="panel-empty">在地图上点击添加测距点位</p>
        <p v-for="(item, index) in segments" :key="index" class="segment-item" :class="{ preview: item.preview }">
          <span>{{ item.preview ? '当前段' : `第 ${index + 1} 段` }}</span>
          <span>{{ item.text }}</span>
        </p>
      </div>

      <div class="panel-actions">
        <el-button size="small" @click="toggleMeasure">{{ measureActive ? '结束测距' : '继续测距' }}</el-button>
        <el-button size="small" type="primary" plain @click="clearMeasure">清除测距</el-button>
      </div>
    </div>

    <!-- 坐标拾取面板 -->
    <div v-if="pickActive" class="tool-panel">
      <div class="panel-head">
        <span class="panel-title">坐标拾取</span>
        <div class="panel-head-actions">
          <el-radio-group v-model="coordFormat" size="small">
            <el-radio-button value="decimal">小数</el-radio-button>
            <el-radio-button value="dms">度分秒</el-radio-button>
          </el-radio-group>
          <span class="panel-close" title="关闭" @click="togglePick">×</span>
        </div>
      </div>

      <div class="coord-input-row">
        <el-input
          v-model="inputText"
          size="small"
          placeholder="经度, 纬度（支持度分秒）"
          clearable
          @keyup.enter="locateByInput"
        />
        <el-button size="small" type="primary" @click="locateByInput">定位</el-button>
      </div>

      <div class="coord-result">
        <span class="coord-label">坐标</span>
        <span class="coord-value">{{ pickedText || '--' }}</span>
        <el-button v-if="pickedText" size="small" text @click="copyCoord">复制</el-button>
      </div>

      <div class="record-actions">
        <el-button size="small" :type="recordMode ? 'success' : 'primary'" plain @click="toggleRecord">
          {{ recordMode ? '记录中' : '记录坐标' }}
        </el-button>
        <el-button size="small" text :disabled="records.length === 0" @click="exportRecords">导出</el-button>
        <el-button size="small" text :disabled="records.length === 0" @click="clearRecords">清空</el-button>
      </div>

      <div v-if="records.length" class="record-list">
        <p class="record-title">坐标记录 <span>{{ records.length }} 条</span></p>
        <div v-for="(item, index) in records" :key="item.id" class="record-item">
          <span class="record-index">{{ index + 1 }}</span>
          <span class="record-value">{{ formatCoord(item.lon, item.lat) }}</span>
          <button type="button" class="record-action" title="定位到该坐标" @click="focusRecord(item)">定位</button>
          <button type="button" class="record-action danger" title="删除该坐标" @click="removeRecord(item)">删除</button>
        </div>
      </div>
      <p v-else-if="recordMode" class="record-empty">点击地图或输入坐标即可自动记录</p>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, toRaw, watch } from 'vue'
import { ElButton, ElInput, ElMessage, ElRadioButton, ElRadioGroup } from 'element-plus'
import 'element-plus/es/components/radio/style/css'
import 'element-plus/es/components/radio-button/style/css'
import Feature from 'ol/Feature'
import VectorLayer from 'ol/layer/Vector'
import VectorSource from 'ol/source/Vector'
import { fromLonLat, toLonLat } from 'ol/proj'
import Point from 'ol/geom/Point'
import LineString from 'ol/geom/LineString'
import { Circle as CircleStyle, Fill, Stroke, Style, Text } from 'ol/style'
import DoubleClickZoom from 'ol/interaction/DoubleClickZoom'
import { getDistance } from 'ol/sphere'
import { formatDistance, formatLonLat, formatLonLatDms, parseCoordinate } from '@/utils/mapToolUtil'

const props = defineProps({
  // 父组件初始化完成后的 OpenLayers 地图实例
  map: { type: Object, required: true }
})

// 三态互斥：none / measure / pick
const MODE = { NONE: 'none', MEASURE: 'measure', PICK: 'pick' }

const mode = ref(MODE.NONE)
const measureActive = computed(() => mode.value === MODE.MEASURE)
const pickActive = computed(() => mode.value === MODE.PICK)
// 结束测距后若还留有测距点位，面板仍需展示分段结果
const measurePanelVisible = computed(() => measureActive.value || measurePoints.value.length > 0)

// 测距点位（EPSG:3857 投影坐标）与鼠标预览点
const measurePoints = ref([])
const previewPoint = ref(null)

const inputText = ref('')
const pickedCoord = ref(null)
// 经纬度展示格式：decimal（小数，6 位） | dms（度分秒）
const coordFormat = ref('decimal')
// 坐标记录：[{ id, lon, lat }]
const records = ref([])
const recordMode = ref(false)

const hover = reactive({ visible: false, x: 0, y: 0, lon: 0, lat: 0, flipX: false })

const formatCoord = (lon, lat) =>
  coordFormat.value === 'dms' ? formatLonLatDms(lon, lat) : formatLonLat(lon, lat)

const hoverText = computed(() => (hover.visible ? formatCoord(hover.lon, hover.lat) : ''))
const pickedText = computed(() =>
  pickedCoord.value ? formatCoord(pickedCoord.value.lon, pickedCoord.value.lat) : ''
)

watch(coordFormat, () => {
  if (pickedCoord.value) inputText.value = pickedText.value
})

/** 两点实际地表距离（米） */
const distance = (a, b) => getDistance(toLonLat(a), toLonLat(b))

// 分段列表：已确定的各段 + 跟随鼠标的「当前段」
const segments = computed(() => {
  const points = measurePoints.value
  const list = []
  for (let i = 1; i < points.length; i++) {
    list.push({ text: formatDistance(distance(points[i - 1], points[i])), preview: false })
  }
  if (previewPoint.value && points.length) {
    list.push({
      text: formatDistance(distance(points[points.length - 1], previewPoint.value)),
      preview: true
    })
  }
  return list
})

const totalText = computed(() => {
  const points = measurePoints.value
  let total = 0
  for (let i = 1; i < points.length; i++) total += distance(points[i - 1], points[i])
  if (previewPoint.value && points.length) total += distance(points[points.length - 1], previewPoint.value)
  return formatDistance(total)
})

/* ---------- 图层 ---------- */

const measureSource = new VectorSource()
const pickSource = new VectorSource()
const recordSource = new VectorSource()

const measureLineStyle = new Style({
  stroke: new Stroke({ color: '#4ec9ff', width: 2 })
})

// 鼠标跟随的预览虚线
const previewLineStyle = new Style({
  stroke: new Stroke({ color: '#4ec9ff', width: 2, lineDash: [6, 4] })
})

const measureVertexStyle = new Style({
  image: new CircleStyle({
    radius: 4,
    fill: new Fill({ color: '#ffd166' }),
    stroke: new Stroke({ color: '#002348', width: 2 })
  })
})

const createLabelStyle = (color) =>
  new Style({
    text: new Text({
      font: '12px sans-serif',
      fill: new Fill({ color }),
      stroke: new Stroke({ color: '#002348', width: 3 }),
      overflow: true
    })
  })

const segmentLabelStyle = createLabelStyle('#ffffff')
const previewLabelStyle = createLabelStyle('#8fd6ff')

const pickMarkerStyle = new Style({
  image: new CircleStyle({
    radius: 7,
    fill: new Fill({ color: '#ff3b30' }),
    stroke: new Stroke({ color: '#ffffff', width: 2 })
  })
})

const recordMarkerStyle = (index) =>
  new Style({
    image: new CircleStyle({
      radius: 8,
      fill: new Fill({ color: '#ff3b30' }),
      stroke: new Stroke({ color: '#ffffff', width: 2 })
    }),
    text: new Text({
      text: String(index),
      font: 'bold 10px sans-serif',
      textAlign: 'center',
      textBaseline: 'middle',
      fill: new Fill({ color: '#ffffff' })
    })
  })

// 这三个是工具自身的辅助图层，由左上角工具按钮控制显隐，不设 title 以免出现在图层切换面板里
const measureLayer = new VectorLayer({ id: 'coordToolsMeasure', source: measureSource, zIndex: 900 })
const pickLayer = new VectorLayer({ id: 'coordToolsPick', source: pickSource, zIndex: 901 })
const recordLayer = new VectorLayer({ id: 'coordToolsRecords', source: recordSource, zIndex: 902 })

// 记录 id -> 要素，避免把 OpenLayers 对象放进 Vue 响应式数据
const recordFeatures = new Map()
let recordSeed = 0

let map = null

/**
 * 坐标工具处于测距 / 拾取状态时，给地图打一个标记，
 * 主图据此暂停波束点选、右键详情等交互，避免两边抢点击事件。
 */
const syncMapFlag = () => {
  if (map) map.set('coordToolActive', mode.value !== MODE.NONE)
}

watch(mode, syncMapFlag)
let hoverTimestamp = 0
let previewTimestamp = 0

/* ---------- 测距渲染 ---------- */

/** 在两点中点放一个分段距离标签 */
const addLabel = (start, end, text, style) => {
  const label = new Feature({ geometry: new Point([(start[0] + end[0]) / 2, (start[1] + end[1]) / 2]) })
  const labelStyle = style.clone()
  labelStyle.getText().setText(text)
  label.setStyle(labelStyle)
  measureSource.addFeature(label)
}

const renderMeasure = () => {
  measureSource.clear()
  const points = measurePoints.value
  if (!points.length) return

  if (points.length > 1) {
    const line = new Feature({ geometry: new LineString(points) })
    line.setStyle(measureLineStyle)
    measureSource.addFeature(line)
  }

  points.forEach((point, index) => {
    const vertex = new Feature({ geometry: new Point(point) })
    vertex.setStyle(measureVertexStyle)
    measureSource.addFeature(vertex)
    if (index > 0) {
      addLabel(points[index - 1], point, formatDistance(distance(points[index - 1], point)), segmentLabelStyle)
    }
  })

  // 鼠标跟随的预览线与预览标签
  if (previewPoint.value) {
    const last = points[points.length - 1]
    const previewLine = new Feature({ geometry: new LineString([last, previewPoint.value]) })
    previewLine.setStyle(previewLineStyle)
    measureSource.addFeature(previewLine)
    addLabel(last, previewPoint.value, formatDistance(distance(last, previewPoint.value)), previewLabelStyle)
  }
}

/* ---------- 交互 ---------- */

const setCursor = (cursor) => {
  if (map) map.getViewport().style.cursor = cursor
}

const handleClick = (event) => {
  if (measureActive.value) {
    const points = measurePoints.value
    const last = points[points.length - 1]
    // 与上一点几乎重合的点击直接忽略，避免产生 0 距离线段
    if (last && distance(last, event.coordinate) < 0.5) return
    measurePoints.value.push(event.coordinate)
    previewPoint.value = null
    renderMeasure()
    return
  }
  if (pickActive.value) applyPick(event.coordinate, { center: false })
}

const handlePointerMove = (event) => {
  // 坐标拾取模式：显示跟随光标的经纬度
  if (pickActive.value) {
    const now = performance.now()
    if (now - hoverTimestamp < 40) return
    hoverTimestamp = now

    const [lon, lat] = toLonLat(event.coordinate)
    hover.lon = lon
    hover.lat = lat
    hover.x = event.pixel[0]
    hover.y = event.pixel[1]
    const size = map.getSize() || [0, 0]
    hover.flipX = event.pixel[0] > size[0] - 300
    // 纵向夹取，保证提示框始终在地图可视范围内
    hover.y = Math.min(event.pixel[1], Math.max(size[1] - 76, 0))
    hover.visible = true
    return
  }

  // 测距模式：预览点跟随鼠标，32ms 节流重绘
  if (measureActive.value && measurePoints.value.length) {
    previewPoint.value = event.coordinate
    const now = performance.now()
    if (now - previewTimestamp > 32) {
      previewTimestamp = now
      renderMeasure()
    }
  }
}

const hideHover = () => {
  hover.visible = false
}

/* ---------- 模式切换 ---------- */

const resetInteractions = () => {
  previewPoint.value = null
  hover.visible = false
  setCursor('')
}

const toggleMeasure = () => {
  if (measureActive.value) {
    mode.value = MODE.NONE
    resetInteractions()
    renderMeasure()
    setDblClickZoom(true)
    return
  }
  mode.value = MODE.MEASURE
  hover.visible = false
  setCursor('crosshair')
  setDblClickZoom(false)
}

/** 测距期间关掉双击缩放，双击只用于结束测距，不会顺带把地图放大 */
let dblClickZoom = null
const setDblClickZoom = (enabled) => {
  if (!map) return
  if (!dblClickZoom) {
    dblClickZoom = map.getInteractions().getArray().find((item) => item instanceof DoubleClickZoom) || null
  }
  if (dblClickZoom) dblClickZoom.setActive(enabled)
}

/** 双击结束测距：与"结束测距"按钮一致，保留已画的点位与分段结果 */
const handleDblClick = (event) => {
  if (!measureActive.value) return
  event.preventDefault()
  event.stopPropagation()
  toggleMeasure()
  ElMessage.info('已结束测距')
}

const clearMeasure = () => {
  measurePoints.value = []
  previewPoint.value = null
  measureSource.clear()
  if (mode.value === MODE.MEASURE) mode.value = MODE.NONE
  setCursor('')
}

const togglePick = () => {
  if (pickActive.value) {
    mode.value = MODE.NONE
    resetInteractions()
    // 关闭时同步移除拾取标记，避免残留红点
    pickSource.clear()
    pickedCoord.value = null
    inputText.value = ''
    return
  }
  const wasMeasure = measureActive.value
  mode.value = MODE.PICK
  previewPoint.value = null
  if (wasMeasure) renderMeasure()
  setCursor('crosshair')
}

/* ---------- 坐标拾取 ---------- */

const applyPick = (coordinate, { center = true } = {}) => {
  const [lon, lat] = toLonLat(coordinate)
  pickedCoord.value = { lon, lat }
  inputText.value = pickedText.value

  pickSource.clear()
  if (recordMode.value) {
    // 记录模式下不再放临时标记，避免与记录点重叠
    addRecord(lon, lat)
  } else {
    const marker = new Feature({ geometry: new Point(coordinate) })
    marker.setStyle(pickMarkerStyle)
    pickSource.addFeature(marker)
  }

  if (center && map) {
    const view = map.getView()
    view.animate({ center: coordinate, zoom: Math.max(view.getZoom() || 4, 8), duration: 300 })
  }
}

const locateByInput = () => {
  const parsed = parseCoordinate(inputText.value)
  if (!parsed) {
    ElMessage.error('请输入正确的经纬度，支持小数或度分秒格式')
    return
  }
  applyPick(fromLonLat([parsed.lon, parsed.lat]), { center: true })
}

const copyCoord = async () => {
  if (!pickedText.value) return
  try {
    await navigator.clipboard.writeText(pickedText.value)
    ElMessage.success('坐标已复制')
  } catch {
    // 非安全上下文（http）下 clipboard 不可用，退化为 execCommand
    const textarea = document.createElement('textarea')
    textarea.value = pickedText.value
    textarea.style.position = 'fixed'
    textarea.style.opacity = '0'
    document.body.appendChild(textarea)
    textarea.select()
    document.execCommand('copy')
    document.body.removeChild(textarea)
    ElMessage.success('坐标已复制')
  }
}

/* ---------- 坐标记录 ---------- */

const toggleRecord = () => {
  recordMode.value = !recordMode.value
}

const addRecord = (lon, lat) => {
  const id = ++recordSeed
  records.value.push({ id, lon, lat })

  const feature = new Feature({ geometry: new Point(fromLonLat([lon, lat])) })
  feature.setStyle(recordMarkerStyle(records.value.length))
  recordFeatures.set(id, feature)
  recordSource.addFeature(feature)
}

const refreshRecordIndexes = () => {
  records.value.forEach((item, index) => {
    recordFeatures.get(item.id)?.setStyle(recordMarkerStyle(index + 1))
  })
}

const removeRecord = (item) => {
  const feature = recordFeatures.get(item.id)
  if (feature) recordSource.removeFeature(feature)
  recordFeatures.delete(item.id)
  records.value = records.value.filter((record) => record.id !== item.id)
  refreshRecordIndexes()
}

const clearRecords = () => {
  records.value = []
  recordFeatures.clear()
  recordSource.clear()
}

const focusRecord = (item) => {
  const coordinate = fromLonLat([item.lon, item.lat])
  pickedCoord.value = { lon: item.lon, lat: item.lat }
  inputText.value = pickedText.value
  if (!map) return
  const view = map.getView()
  view.animate({ center: coordinate, zoom: Math.max(view.getZoom() || 4, 8), duration: 300 })
}

/** 导出 CSV：同时保留小数与度分秒两种格式，便于二次编辑 */
const exportRecords = () => {
  if (!records.value.length) return
  const header = '序号,经度,纬度,小数格式,度分秒格式'
  const rows = records.value.map((item, index) =>
    [
      index + 1,
      item.lon,
      item.lat,
      `"${formatLonLat(item.lon, item.lat)}"`,
      `"${formatLonLatDms(item.lon, item.lat)}"`
    ].join(',')
  )
  const blob = new Blob([`\ufeff${[header, ...rows].join('\n')}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `坐标记录_${Date.now()}.csv`
  link.click()
  URL.revokeObjectURL(url)
  ElMessage.success(`已导出 ${records.value.length} 条坐标记录`)
}

/* ---------- 生命周期 ---------- */

onMounted(() => {
  map = toRaw(props.map)
  map.addLayer(measureLayer)
  map.addLayer(pickLayer)
  map.addLayer(recordLayer)
  // 用 singleclick 打点：双击时 OL 不会派发 singleclick，避免双击结束前多插两个点
  map.on('singleclick', handleClick)
  map.on('dblclick', handleDblClick)
  map.on('pointermove', handlePointerMove)
  map.getViewport().addEventListener('mouseleave', hideHover)
  syncMapFlag()
})

onBeforeUnmount(() => {
  if (!map) return
  map.un('singleclick', handleClick)
  map.un('dblclick', handleDblClick)
  map.un('pointermove', handlePointerMove)
  if (dblClickZoom) dblClickZoom.setActive(true)
  map.getViewport().removeEventListener('mouseleave', hideHover)
  map.removeLayer(measureLayer)
  map.removeLayer(pickLayer)
  map.removeLayer(recordLayer)
  map.set('coordToolActive', false)
  setCursor('')
  map = null
})
</script>

<style scoped>
.coord-tools {
  position: absolute;
  inset: 0;
  z-index: 120;
  pointer-events: none;
  color: var(--text-sub, #16232e);
  font-size: 12px;
}

.hover-coord {
  position: absolute;
  z-index: 3;
  transform: translate(14px, 14px);
  padding: 6px 10px;
  max-width: 280px;
  background: var(--panel-bg, #e9f1f8);
  border: 1px solid var(--border-color, #9fb9ce);
  border-radius: var(--radius, 4px);
  box-shadow: var(--shadow-panel);
  white-space: nowrap;
  line-height: 16px;
}

.hover-coord.flip-x {
  transform: translate(calc(-100% - 14px), 14px);
}

.hover-value {
  display: block;
  color: var(--text-main, #04080c);
  font-size: 13px;
  font-family: Menlo, Consolas, monospace;
}

.hover-coord em,
.hover-coord i {
  display: block;
  font-style: normal;
  font-size: 11px;
}

.hover-coord em {
  color: var(--text-muted, #3a4b59);
}

.hover-coord i {
  color: var(--brand-color, #0d6f96);
}

.tool-bar {
  position: absolute;
  z-index: 2;
  right: 8px;
  bottom: 8px;
  display: flex;
  gap: 4px;
  padding: 3px;
  background: var(--panel-bg, #e9f1f8);
  border: 1px solid var(--border-color, #9fb9ce);
  border-radius: var(--radius, 4px);
  pointer-events: auto;
}

.tool-btn {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  color: var(--text-sub, #16232e);
  background: transparent;
  border: 0;
  border-radius: 4px;
  font-size: 12px;
  white-space: nowrap;
  cursor: pointer;
}

.tool-btn:hover {
  background: var(--brand-soft, rgba(13, 111, 150, 0.1));
}

.tool-btn.active {
  color: var(--text-on-brand, #f2fbff);
  background: var(--brand-color, #0d6f96);
}

.tool-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--status-warning, #b47a17);
}

.tool-dot.measure {
  background: var(--brand-color, #0d6f96);
}

.tool-dot.pick {
  background: var(--status-warning, #b47a17);
}

.tool-panel {
  position: absolute;
  z-index: 1;
  left: 35px;
  top: 6px;
  width: min(320px, 44%);
  max-height: calc(100% - 140px);
  padding: 6px 8px;
  overflow: auto;
  background: var(--panel-bg, #e9f1f8);
  border: 1px solid var(--border-color, #9fb9ce);
  border-radius: var(--radius, 4px);
  box-shadow: var(--shadow-panel);
  pointer-events: auto;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.panel-title {
  font-weight: 600;
  color: var(--text-main, #04080c);
}

.panel-total {
  color: var(--status-warning, #b47a17);
  font-weight: 600;
}

.segment-list {
  max-height: 96px;
  overflow: auto;
  padding-right: 2px;
}

.panel-empty {
  margin: 0;
  color: var(--text-muted, #3a4b59);
  line-height: 18px;
}

.segment-item {
  display: flex;
  justify-content: space-between;
  margin: 0;
  padding: 2px 0;
  border-bottom: 1px dashed var(--border-soft, #d2e0ec);
}

.segment-item.preview {
  color: var(--brand-color, #0d6f96);
}

.panel-actions {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}

.panel-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.panel-head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.panel-head-actions :deep(.el-radio-group) {
  flex-wrap: nowrap;
}

.panel-head-actions :deep(.el-radio-button__inner) {
  padding: 4px 8px;
}

.panel-close {
  cursor: pointer;
  font-size: 16px;
  line-height: 1;
  color: var(--text-muted, #3a4b59);
}

.panel-close:hover {
  color: var(--text-main, #04080c);
}

.coord-input-row {
  display: flex;
  gap: 6px;
}

.coord-result {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  padding: 4px 8px;
  background: var(--brand-soft, rgba(13, 111, 150, 0.1));
  border: 1px solid var(--border-soft, #d2e0ec);
  border-radius: var(--radius-sm, 4px);
}

.coord-label {
  color: var(--text-muted, #3a4b59);
  white-space: nowrap;
}

.coord-value {
  flex: 1;
  min-width: 0;
  color: var(--text-main, #04080c);
  font-size: 12px;
  font-family: Menlo, Consolas, monospace;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
}

.record-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.record-list {
  margin-top: 6px;
  max-height: 96px;
  overflow: auto;
}

.record-title {
  margin: 0 0 4px;
  color: var(--text-muted, #3a4b59);
  font-size: 11px;
}

.record-title span {
  color: var(--text-sub, #16232e);
}

.record-item {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0;
  padding: 3px 0;
  border-bottom: 1px dashed var(--border-soft, #d2e0ec);
}

.record-index {
  flex: none;
  width: 14px;
  height: 14px;
  line-height: 14px;
  text-align: center;
  border-radius: 50%;
  background: var(--status-danger, #c14a3d);
  color: var(--text-on-brand, #ffffff);
  font-size: 10px;
}

.record-value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-main, #04080c);
  font-size: 11px;
  font-family: Menlo, Consolas, monospace;
}

.record-action {
  flex: none;
  padding: 0 2px;
  border: 0;
  background: transparent;
  color: var(--brand-color, #0d6f96);
  font-size: 11px;
  cursor: pointer;
}

.record-action.danger {
  color: var(--status-danger, #c14a3d);
}

.record-action:hover {
  text-decoration: underline;
}

.record-empty {
  margin: 6px 0 0;
  color: var(--text-muted, #3a4b59);
  font-size: 11px;
}

@media (max-width: 640px) {
  .tool-btn {
    padding: 4px 7px;
  }

  .tool-panel {
    right: 8px;
    width: calc(100% - 16px);
    max-width: 300px;
  }
}
</style>
