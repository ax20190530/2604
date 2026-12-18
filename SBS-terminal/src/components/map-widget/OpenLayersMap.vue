<!--
  ============================================================================
  OpenLayersMap —— 可复用地图组件（Vue3 + OpenLayers）
  ============================================================================

  单文件自包含组件 + 自带图标资源，整个 map-widget 文件夹复制到新项目即可复用：
    map-widget/
    ├── OpenLayersMap.vue
    ├── MapCoordTools.vue   坐标拾取 / 测距 / 坐标记录（模板内随地图实例挂载）
    └── assets/
        ├── satellite.svg      卫星图标（白色填充，可着色）
        └── dingwei.png        设备图标

  【依赖】
    - vue@3
    - ol@9                 （OpenLayers）
    - ol-layerswitcher     （图层切换控件）
    - element-plus         （弹窗描述列表 / 菜单等基础组件，图标按需自动引入）

  【使用方式】
    import OpenLayersMap from '@/map-widget/OpenLayersMap.vue'
    <OpenLayersMap
        :spot-beam-data-b="spotBeamDataB"
        :spot-beam-data-g="spotBeamDataG"
        :satellite-list="satelliteList"
        :location="location"
        :config-info="configInfo"
        :channel-data="channelData"
        height="100%"
        tile-url="https://tile.openstreetmap.org"
        @beam-click="onBeamClick"
        @satellite-click="onSatelliteClick"
    />

  【图层约定】图层切换控件（show-layer-switcher）依次展示：
    BGAN区域波束覆盖图 / BGAN窄点波束覆盖图
    目标位置 / 设备位置 / 卫星位置 三个图层只渲染不设 title，因此不出现在切换面板

  【事件】
    beam-click({ data, spotBeamId, beamType, type, lng, lat, pixel, feature })
                                         点击区域波束多边形（点波束覆盖区）；
                                         窄点波束不支持点选，点击不派发事件；
                                         点击空白处或切换卫星时派发 null
    satellite-click(satellite)           点击卫星图标（切换当前卫星）

  【图标 / 视野相关可选配置】
    satellite-icon-url   卫星图标地址（默认内置 satellite.svg；资源缺失自动回退 Canvas 图标）
    device-icon-url      设备图标地址（默认内置 dingwei.png）
    auto-fit-view        首次拿到卫星/设备坐标后自动缩放视野（默认 true）
    center / zoom        初始中心与层级
    selectable           是否允许点选卫星 / 波束（注册完成后由宿主置为 false 锁定选择）

  说明：组件不提供对外方法（无 defineExpose），交互全部通过 props / emits 完成。
  ============================================================================
-->
<template>
    <div class="ol-map-widget" :style="{ height: height }">
        <!-- 地图容器 -->
        <div class="ol-map-canvas" ref="mapRef"></div>

        <!-- 右键详情 -->
        <div class="ol-popup" ref="popupRef">
            <div class="drop-ev"></div>
            <el-descriptions :title="formPopup.title || '--'" border :column="1">
                <template #extra>
                    <div class="popup-extra">
                        <el-icon class="popup-close" @click="closePopup">
                            <svg viewBox="0 0 24 24" width="1em" height="1em">
                                <path fill="currentColor"
                                    d="M18.3 5.7 12 12l6.3 6.3-1.4 1.4L10.6 13.4 4.3 19.7 2.9 18.3 9.2 12 2.9 5.7 4.3 4.3l6.3 6.3 6.3-6.3z" />
                            </svg>
                        </el-icon>
                    </div>
                </template>
                <el-descriptions-item v-if="formPopup.type === 1" label="卫星：">
                    {{ `${formPopup.satelliteName}${formPopup.satelliteId}` || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 1" label="位置：">
                    {{ formPopup.location || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 1" label="主用频率：">
                    {{ formPopup.primaryFreq || formPopup.receiveFreq || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 1" label="备用频率：">
                    {{ formPopup.alternateFreq || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 3" label="波束号：">
                    {{ formPopup.spotBeamId || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 3" label="波束类型：">
                    {{ formPopup.spotBeamLabel || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 3" label="前向频率：" min-width="95">
                    {{ formPopup.lBandFreq || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 3" label="返回频率：">
                    {{ formPopup.registerFreq || '--' }}
                </el-descriptions-item>
                <el-descriptions-item v-if="formPopup.type === 3" label="用户数量：">
                    {{ formPopup.userNumber || 0 }}
                </el-descriptions-item>
            </el-descriptions>
        </div>

        <!-- 坐标拾取 / 坐标记录（依赖地图实例，就绪后再挂载） -->
        <MapCoordTools v-if="olMap" :map="olMap" />
    </div>
</template>

<script setup>
import { ref, reactive, watch, onMounted, onBeforeUnmount, nextTick } from 'vue'
import MapCoordTools from './MapCoordTools.vue'


// 样式随组件自包含，宿主项目无需额外引入
import 'ol/ol.css'
import 'ol-layerswitcher/dist/ol-layerswitcher.css'

// ---------- 组件自带图标资源（随 map-widget 文件夹一起复制 / 打包） ----------
import satelliteIconAsset from './assets/satellite.svg'
import deviceIconAsset from './assets/dingwei.png'

// ---------- OpenLayers ----------
import Map from 'ol/Map'
import View from 'ol/View'
import TileLayer from 'ol/layer/Tile'
import VectorLayer from 'ol/layer/Vector'
import VectorSource from 'ol/source/Vector'
import { XYZ } from 'ol/source'
import Feature from 'ol/Feature'
import { Overlay } from 'ol'
import Point from 'ol/geom/Point'
import Polygon from 'ol/geom/Polygon'
import { Style, Fill, Stroke, Text, Icon } from 'ol/style'
import { fromLonLat, toLonLat } from 'ol/proj'
import { boundingExtent } from 'ol/extent'
import { getDistance } from 'ol/sphere'
import LayerSwitcher from 'ol-layerswitcher'

// ============================================================================
// 内联工具 / 常量 / 样式 / 图层 / 波束（原本体即一个文件，方便整体复制）
// ============================================================================
/**
 * 纯工具函数：不依赖 Vue / OpenLayers，可独立复用与单测
 */

/** 字符串转 JSON，失败返回 null */
const stringToJson = (str) => {
    try {
        return JSON.parse(str)
    } catch (e) {
        return null
    }
}

const isNull = (value) => value === null || value === undefined

/**
 * 解析轨道位置 / 经纬度字符串
 * 兼容：87.5 / "87.5E" / "87.5°E" / "东经87.5度" / "12.3W" / "30.6N"
 * 直接 parseFloat 遇到 "东经87.5度"、"E87.5" 会得到 NaN，导致标记不渲染
 */
const parseLonLatStr = (str) => {
    if (isNull(str) || str === '') return null
    if (typeof str === 'number') return Number.isNaN(str) ? null : str
    const s = String(str).trim().toUpperCase()
    const m = s.match(/-?\d+(\.\d+)?/)
    if (!m) return null
    const num = parseFloat(m[0])
    if (Number.isNaN(num)) return null
    if (s.includes('W') || s.includes('S') || s.includes('西') || s.includes('南')) {
        return -Math.abs(num)
    }
    return Math.abs(num)
}

/** 卫星经度候选字段，兼容不同后端命名 */
const SATELLITE_LNG_FIELDS = [
    'longitude',
    'location',
    'lon',
    'longitudeE',
    'orbitalPosition',
    'position',
    'satelliteLocation',
]

/**
 * 解析卫星坐标：优先使用明确的 longitude/latitude，其次解析轨道位置字符串
 * @returns {{longitude:number, latitude:number}|null}
 */
const resolveSatelliteCoord = (item) => {
    if (!item) return null
    const latRaw = isNull(item.latitude) ? item.lat : item.latitude
    let lat = isNull(latRaw) ? 0 : Number(latRaw)
    if (Number.isNaN(lat)) lat = parseLonLatStr(latRaw)
    if (isNull(lat) || Number.isNaN(lat)) lat = 0

    for (const key of SATELLITE_LNG_FIELDS) {
        const raw = item[key]
        if (isNull(raw) || raw === '' || Array.isArray(raw) || typeof raw === 'object') continue
        const num = Number(raw)
        const lng = Number.isNaN(num) ? parseLonLatStr(raw) : num
        if (!isNull(lng) && !Number.isNaN(lng)) return { longitude: lng, latitude: lat }
    }
    return null
}

/** 图标资源随组件文件夹携带；若宿主用 svg-sprite 等 loader 返回非字符串，退回 public 路径 */
const DEFAULT_SATELLITE_ICON_URL =
    typeof satelliteIconAsset === 'string' ? satelliteIconAsset : '/icon/satellite.svg'
const DEFAULT_DEVICE_ICON =
    typeof deviceIconAsset === 'string' ? deviceIconAsset : '/img/dingwei.png'

/** 卫星图标颜色：当前选中 / 其他 */
const SATELLITE_COLORS = {
    active: '#FF9800',
    normal: '#607D8B',
}

/** 业务特例：需要额外着色的波束号（按新项目调整或清空） */
const SPECIAL_BEAMS_B = [65, 51, 64, 79]
const SPECIAL_BEAMS_G = [83, 78, 68]

/** 点波束图层 id */
const BEAM_LAYER_IDS = {
    wide: 'wideDots',
    narrow: 'narrowDots',
}

/** 卫星 / 设备 / 目标图层 id */
const LAYER_IDS = {
    satellite: 'satelliteLocation',
    device: 'deviceLocation',
    target: 'targetLocation',
}

/**
 * OpenLayers 样式工厂：标记图标、卫星图标、波束多边形
 */

/** 按业务类型生成波束多边形样式 */
const getPolygonStyle = (type) => {
    if (!type)
        return new Style({
            stroke: new Stroke({ color: 'rgba(0,0,0,1)', width: 1 }),
            fill: new Fill({ color: 'rgba(0,0,0,.2)' }),
        })
    if (type === 1)
        return new Style({
            stroke: new Stroke({ color: 'rgba(0,0,255,1)', width: 1 }),
            fill: new Fill({ color: 'rgba(0,0,255,.15)' }),
        })
    if (type === 2)
        return new Style({
            stroke: new Stroke({ color: 'rgba(0,255,0,1)', width: 1 }),
            fill: new Fill({ color: 'rgba(0,255,0,.2)' }),
        })
    if (type === 3)
        return new Style({
            stroke: new Stroke({ color: 'rgba(0,0,255,1)', width: 5 }),
            fill: new Fill({ color: 'rgba(0,0,255,.15)' }),
        })
    if (type === 4)
        return new Style({
            stroke: new Stroke({ color: 'rgba(0,255,0,1)', width: 5 }),
            fill: new Fill({ color: 'rgba(0,255,0,.2)' }),
        })
    if (type === 5)
        return new Style({
            stroke: new Stroke({ color: 'rgba(231, 64, 50,1)', width: 1 }),
            fill: new Fill({ color: 'rgba(231, 64, 50,.2)' }),
        })
    if (type === 'G')
        return new Style({
            stroke: new Stroke({ color: 'rgba(252, 196, 36,1)', width: 1 }),
            fill: new Fill({ color: 'rgba(252, 196, 36,.2)' }),
        })
    if (type === 'G4')
        return new Style({
            stroke: new Stroke({ color: 'rgba(252, 196, 36,1)', width: 5 }),
            fill: new Fill({ color: 'rgba(252, 196, 36,.2)' }),
        })
    // 兜底，避免返回 undefined 导致 ol 渲染异常
    return new Style({
        stroke: new Stroke({ color: 'rgba(0,0,0,1)', width: 1 }),
        fill: new Fill({ color: 'rgba(0,0,0,.2)' }),
    })
}

/**
 * 卫星图标兜底样式：Canvas 绘制，不依赖图片资源与 Icon.color 着色
 */
const createSatelliteStyle = (color, scale = 1) => {
    const size = 64
    const canvas = document.createElement('canvas')
    canvas.width = size
    canvas.height = size
    const ctx = canvas.getContext('2d')
    const c = size / 2
    ctx.clearRect(0, 0, size, size)

    // 外发光，保证灰蓝色图标在浅色底图上也清晰
    const glow = ctx.createRadialGradient(c, c, 3, c, c, 28)
    glow.addColorStop(0, color + '66')
    glow.addColorStop(1, color + '00')
    ctx.beginPath()
    ctx.arc(c, c, 28, 0, Math.PI * 2)
    ctx.fillStyle = glow
    ctx.fill()

    const roundRect = (x, y, w, h, r) => {
        ctx.beginPath()
        ctx.moveTo(x + r, y)
        ctx.arcTo(x + w, y, x + w, y + h, r)
        ctx.arcTo(x + w, y + h, x, y + h, r)
        ctx.arcTo(x, y + h, x, y, r)
        ctx.arcTo(x, y, x + w, y, r)
        ctx.closePath()
    }

    ctx.save()
    ctx.translate(c, c)
    ctx.rotate(-Math.PI / 4)
    ctx.fillStyle = color
    ctx.strokeStyle = '#ffffff'
    ctx.lineWidth = 3
    // 星体
    roundRect(-9, -13, 18, 26, 4)
    ctx.fill()
    ctx.stroke()
    // 左右太阳翼
    roundRect(-29, -8, 16, 16, 3)
    ctx.fill()
    ctx.stroke()
    roundRect(13, -8, 16, 16, 3)
    ctx.fill()
    ctx.stroke()
    ctx.restore()

    return new Style({
        image: new Icon({
            img: canvas,
            imgSize: [size, size],
            scale,
            anchor: [0.5, 0.5],
        }),
    })
}

/**
 * 图层工厂：底图、各类业务矢量图层
 */

/** XYZ 底图图层 */
const createTileLayer = (tileUrl) =>
    new TileLayer({
        source: new XYZ({ url: `${tileUrl}/{z}/{x}/{y}.png` }),
    })

/** 业务矢量图层组：波束 / 目标 / 设备 / 卫星（后三者不设 title，不进入图层切换面板） */
const createNamedVectorLayers = () => [
    new VectorLayer({
        id: BEAM_LAYER_IDS.wide,
        title: 'BGAN区域波束覆盖图',
        source: new VectorSource(),
        visible: true,
    }),
    new VectorLayer({
        id: BEAM_LAYER_IDS.narrow,
        title: 'BGAN窄点波束覆盖图',
        source: new VectorSource(),
        visible: false,
    }),
    new VectorLayer({
        id: LAYER_IDS.target,
        source: new VectorSource(),
        visible: true,
        opacity: 0.9,
    }),
    new VectorLayer({
        id: LAYER_IDS.device,
        source: new VectorSource(),
        visible: true,
    }),
    new VectorLayer({
        id: LAYER_IDS.satellite,
        source: new VectorSource(),
        visible: true,
    }),
]

/**
 * 点波束数据处理：频率聚合、几何点解析、排序与控守波束选取
 */

/** 经度归一化到 0~360（部分后端用 [0,360] 表示西经） */
const normalizeLng = (lng) => (lng < 0 ? lng + 360 : lng)

const joinFreqs = (list) => (list || []).join(',')

/**
 * 按波束号汇总通道频率
 * @param {Array} channelData 通道数据 [{ bearType, spotBeamId, frequency }]
 * @param {string|number} spotBeamId
 * @returns {{lBandFreq:string, registerFreq:string}}
 */
const getBeamFreqs = (channelData, spotBeamId) => {
    const obj = { lBandFreq: '', registerFreq: '' }
    if (isNull(spotBeamId)) return obj
    const lBands = []
    const registers = []
    ;(channelData || []).forEach((item) => {
        const bearType = item.bearType || ''
        if (item.spotBeamId !== spotBeamId) return
        if (bearType === 15) lBands.push(item.frequency)
        if (bearType > 0 && bearType < 12) registers.push(item.frequency)
    })
    obj.lBandFreq = joinFreqs(lBands)
    obj.registerFreq = joinFreqs(registers)
    return obj
}

const parseFreq = (item) => {
    const fwdData = stringToJson(item.fwdFreq) || []
    return {
        fwdFreq: joinFreqs(fwdData),
        retFreq: joinFreqs(
            (fwdData || []).flatMap((fwd) => {
                const retMapList = stringToJson(item.retFreq) || []
                return retMapList.flatMap((retMap) => retMap?.[fwd] || [])
            })
        ),
    }
}

const parseBeamItem = (item) => {
    const list = []
    const lonLats = stringToJson(item?.position) || []
    lonLats.forEach((lonLat) => {
        if (!lonLat || lonLat.length < 2) return
        list.push(fromLonLat([normalizeLng(lonLat[1]), lonLat[0]]))
    })
    return {
        type: item?.beamType,
        spotBeamId: item.spotBeamId,
        ...parseFreq(item),
        list,
    }
}

/**
 * 解析 B 体制波束数据，按 beamType 拆分宽点 / 窄点
 * @param {Array} data
 * @param {{longitude?:number, latitude?:number}} origin 设备位置，用于计算波束距离
 */
const parseSpotBeamDataB = (data, origin = {}) => {
    const wideDots = []
    const narrowDots = []
    const point =
        origin.longitude && origin.latitude ? fromLonLat([origin.longitude, origin.latitude]) : null

    ;(data || []).forEach((item) => {
        const beam = parseBeamItem(item)
        if (item?.beamType === 1) wideDots.push(beam)
        else narrowDots.push(beam)
    })
    return { point, wideDots, narrowDots }
}

/**
 * 解析 G 体制（GSPS）波束数据
 * @param {Array} data
 */
const parseSpotBeamDataG = (data) => {
    const narrowDots = (data || []).map(parseBeamItem)
    return { narrowDots }
}

/** 按与设备的距离升序 */
const sortBeamsByDistance = (data) => {
    ;(data || []).sort((a, b) => a.distance - b.distance)
    return data
}

/**
 * 计算控守波束号集合：配置里有且卫星一致时用配置，否则取距离最近的 N 个
 */
const resolveBeamIds = (data, number, satelliteId, configInfo, cfgKey) => {
    const cfgVal = stringToJson(configInfo?.[cfgKey])
    if (Array.isArray(cfgVal) && cfgVal.length && satelliteId === configInfo?.satelliteId) {
        return cfgVal
    }
    return (data || [])
        .slice()
        .sort((a, b) => a.distance - b.distance)
        .slice(0, number)
        .map((d) => d.spotBeamId)
}


// ---------- Props ----------
const props = defineProps({
    /** 地图高度 */
    height: { type: String, default: '100%' },
    /** 设备（地球站）位置 { longitude, latitude, satelliteId } */
    location: { type: Object, default: () => ({}) },
    /** 卫星列表，项需包含 satelliteId / location / satelliteNo */
    satelliteList: { type: Array, default: () => [] },
    /** B 体制点波束数据 */
    spotBeamDataB: { type: Array, default: () => [] },
    /** G 体制点波束数据 */
    spotBeamDataG: { type: Array, default: () => [] },
    /** 最新配置 { satelliteId, narrowSpotBeamId, regionalSpotBeamId } */
    configInfo: { type: Object, default: () => ({}) },
    /** 通道频率数据，用于右键波束详情 */
    channelData: { type: Array, default: () => [] },
    /** 瓦片服务地址（不含 /{z}/{x}/{y}.png） */
    tileUrl: { type: String, default: 'https://tile.openstreetmap.org' },
    /** 卫星图标地址，默认复用项目现成的 /icon/satellite.svg；资源缺失自动回退 Canvas 图标 */
    satelliteIconUrl: { type: String, default: '' },
    /** 设备图标地址，默认内置 data URI */
    deviceIconUrl: { type: String, default: '' },
    /** 首次拿到卫星 / 设备坐标时，是否自动缩放视野以包含它们 */
    autoFitView: { type: Boolean, default: true },
    /** 初始中心 [lng, lat] */
    center: { type: Array, default: () => [121.06, 30.67] },
    /** 初始层级 */
    zoom: { type: Number, default: 4 },
    /** 是否显示图层切换控件 */
    showLayerSwitcher: { type: Boolean, default: true },
    /** 是否允许点选卫星 / 波束（网络注册完成后由宿主置为 false，锁定选择） */
    selectable: { type: Boolean, default: true },
})

// ---------- Emits ----------
const emit = defineEmits([
    'beam-click',
    'satellite-click',
])

// ============================================================================
// 卫星图标资源探测：优先用项目现成 /icon/satellite.svg，缺失时回退 Canvas 图标
// ============================================================================
let satelliteIconAvailable = null // null 未探测 / true 可用 / false 不可用

const probeSatelliteIcon = (url) => {
    if (satelliteIconAvailable !== null) return
    satelliteIconAvailable = true
    const img = new Image()
    img.onerror = () => {
        satelliteIconAvailable = false
        // 宿主项目里没有该资源时，回退 Canvas 图标重绘一次
        handleSatelliteLocation(props.location?.satelliteId, props.satelliteList || [])
    }
    img.src = url
}

// ============================================================================
// 组件状态
// ============================================================================
const mapRef = ref(null)
const popupRef = ref(null)

// 波束数据应用：解析后写入内部状态（供监听器调用）
/** 只保留当前卫星的波束；没有 satelliteId 的数据视为通用数据，保留 */
const filterBeamsBySatellite = (data) => {
    const active = activeSatelliteId.value
    if (isNull(active)) return data || []
    return (data || []).filter((item) => isNull(item?.satelliteId) || item.satelliteId === active)
}

const applySpotBeamDataB = (data) => {
    const parsed = parseSpotBeamDataB(filterBeamsBySatellite(data), formMap)
    formMap.wideDots = parsed.wideDots
    formMap.narrowDots = parsed.narrowDots
}

const applySpotBeamDataG = (data) => {
    formMap.narrowDotsG = parseSpotBeamDataG(filterBeamsBySatellite(data)).narrowDots
}

// 当前选中的卫星：点击卫星图标可切换，波束图随卫星切换
const activeSatelliteId = ref(props.location?.satelliteId ?? null)

const olPopup = ref(null)
const randomBeamG = ref([])

const formPopup = reactive({
    type: '',
    title: '',
    satelliteName: '',
    satelliteId: '',
    location: '',
    primaryFreq: '',
    alternateFreq: '',
    receiveFreq: '',
    spotBeamId: '',
    spotBeamLabel: '',
    lBandFreq: '',
    registerFreq: '',
    userNumber: '',
})

const formMap = reactive({
    longitude: '',
    latitude: '',
    channelData: [],
    wideDots: [],
    narrowDots: [],
    narrowDotsG: [],
    cWideDots: [],
    cNarrowDots: [],
})

// 地图相关实例
let map = null
let checkFeature = {}
let resizeObserver = null
// 当前被点击选中的波束
let selectedBeamFeature = null
let selectedBeamBaseStyle = null

// ============================================================================
// 标记样式
// ============================================================================
const closePopup = () => {
    if (olPopup.value) olPopup.value.setPosition(undefined)
}

// 将所选图标重置为初始颜色
function restartIconColor() {
    if (!checkFeature || !checkFeature.ol_uid) return
    const style = checkFeature.getStyle()
    const src = style?.getImage?.()?.getSrc?.()
    if (!src) {
        checkFeature = {}
        return
    }
    const data = checkFeature.values_?.data || {}
    checkFeature.setStyle(
        new Style({
            image: new Icon({
                color: data.unitColor || '#ffffff',
                crossOrigin: 'anonymous',
                src,
                scale: 0.1,
            }),
        })
    )
    checkFeature = {}
}


// ============================================================================
// 标记（卫星 / 设备点位）
// ============================================================================
const createMarker = (source, markerStyle, data) => {
    if (!source || !markerStyle || !data) return
    const marker = new Feature({
        geometry: new Point(fromLonLat([data.longitude, data.latitude])),
        data,
    })
    marker.setStyle(markerStyle)
    source.addFeature(marker)
    return marker
}

let hasFittedView = false
let fitTimer = null

// 首次拿到卫星 / 设备坐标后自动缩放视野，保证它们真的在可视区域内
const fitViewToData = () => {
    if (!map || !props.autoFitView || hasFittedView) return
    const coords = []
    let hasDevice = false
    ;(props.satelliteList || []).forEach((s) => {
        const coord = resolveSatelliteCoord(s)
        if (coord) coords.push(fromLonLat([coord.longitude, coord.latitude]))
    })
    const { longitude, latitude } = props.location || {}
    if (!isNull(longitude) && !isNull(latitude)) {
        coords.push(fromLonLat([Number(longitude), Number(latitude)]))
        hasDevice = true
    }
    if (!coords.length) return
    const extent = boundingExtent(coords)
    // 只有卫星（都在赤道上，包围盒高度为 0）时不要贴到最大层级，否则会糊成一片
    map.getView().fit(extent, {
        padding: [60, 60, 60, 60],
        maxZoom: hasDevice ? 6 : 4,
        duration: 600,
    })
    hasFittedView = true
}

// 等卫星、设备两个监听都处理完再拟合，避免只按单边坐标缩放
const scheduleFit = () => {
    if (!props.autoFitView || hasFittedView) return
    if (fitTimer) clearTimeout(fitTimer)
    fitTimer = setTimeout(() => {
        fitTimer = null
        fitViewToData()
    }, 80)
}

// 处理卫星位置
const handleSatelliteLocation = (satelliteId, satelliteList) => {
    if (!map || !Array.isArray(satelliteList)) return
    const source = getLayerSourceById('satelliteLocation')
    if (!source) return
    source.clear()
    // 优先复用项目现成图标 /icon/satellite.svg，资源缺失时自动回退 Canvas 图标
    const iconUrl = props.satelliteIconUrl || DEFAULT_SATELLITE_ICON_URL
    probeSatelliteIcon(iconUrl)
    const useImageIcon = satelliteIconAvailable !== false
    // 高亮当前选中卫星（点击卫星图标可切换）
    const currentSatelliteId = activeSatelliteId.value ?? satelliteId
    let drawn = 0
    satelliteList.forEach((item) => {
        const coord = resolveSatelliteCoord(item)
        if (!coord) return
        const data = { ...item, ...coord }
        // 兼容两种数据结构：satelliteId 或 id
        const isActive = (item.satelliteId ?? item.id) === currentSatelliteId
        const color = isActive ? SATELLITE_COLORS.active : SATELLITE_COLORS.normal
        const satelliteStyle = useImageIcon
            ? new Style({
                image: new Icon({
                    color,
                    crossOrigin: 'anonymous',
                    src: iconUrl,
                    // 原图 200px，统一压到 64px 再按 scale 缩放，保证不同宿主显示一致
                    // 选中态放大一点，切换反馈更明显
                    scale: isActive ? 0.3 : 0.25,
                    anchor: [0.5, 1],
                }),
            })
            : createSatelliteStyle(color, isActive ? 0.2 : 0.16)
        createMarker(source, satelliteStyle, data)
        drawn++
    })
    if (drawn === 0 && satelliteList.length) {
        console.warn(
            '[OpenLayersMap] 卫星坐标解析失败，未渲染任何卫星，请检查 location / longitude 字段：',
            satelliteList[0]
        )
    }
    scheduleFit()
}

// 点击卫星图标：切换当前卫星，并让波束图跟随该卫星
function switchSatellite(satellite) {
    const nextId = satellite?.satelliteId ?? satellite?.id ?? null
    activeSatelliteId.value = nextId
    handleSatelliteLocation(nextId, props.satelliteList || [])
    if (Array.isArray(props.spotBeamDataB) && props.spotBeamDataB.length) applySpotBeamDataB(props.spotBeamDataB)
    if (Array.isArray(props.spotBeamDataG) && props.spotBeamDataG.length) applySpotBeamDataG(props.spotBeamDataG)
    clearBeamHighlight()
    emit('beam-click', null)
    emit('satellite-click', satellite)
}

// 处理设备位置
const handleDeviceLocation = (longitude, latitude) => {
    if (isNull(longitude) || isNull(latitude) || !map) return
    const source = getLayerSourceById('deviceLocation')
    if (!source) return
    source.clear()
    const deviceStyle = new Style({
        image: new Icon({
            anchor: [0.5, 1],
            crossOrigin: 'anonymous',
            src: props.deviceIconUrl || DEFAULT_DEVICE_ICON,
            // 原图 200x200，统一压到 64px 再按 scale 缩放
            scale: 0.16,
        }),
    })
    createMarker(source, deviceStyle, { longitude: Number(longitude), latitude: Number(latitude) })
    scheduleFit()
}

// ============================================================================
// 波束（点波束覆盖区）
// ============================================================================
const getLayerSourceById = (id) => {
    if (!map) return null
    let layer = null
    map.getLayers().forEach((la) => {
        if (la.values_.id === id) layer = la
    })
    return layer ? layer.getSource() : null
}

// 控守状态下的波束重着色
const handleCNarrowDots = (data) => {
    resetBeamSelection()
    const source = getLayerSourceById('narrowDots')
    if (!source) return
    const polygons = source.getFeatures().filter((f) => f.getGeometry().getType() === 'Polygon')
    polygons.forEach((polygonFeature) => {
        const fd = polygonFeature.values_.data
        let polygonStyle = getPolygonStyle(fd?.type)
        if ((data || []).includes(fd?.spotBeamId)) polygonStyle = getPolygonStyle(4)
        polygonFeature.setStyle(polygonStyle)
    })
}

const handleCNarrowDotsG = (data) => {
    resetBeamSelection()
    const source = getLayerSourceById('narrowDotsG')
    if (!source) return
    const polygons = source.getFeatures().filter((f) => f.getGeometry().getType() === 'Polygon')
    polygons.forEach((polygonFeature) => {
        const fd = polygonFeature.values_.data
        let polygonStyle = getPolygonStyle('G')
        if ((data || []).includes(fd?.spotBeamId)) polygonStyle = getPolygonStyle('G4')
        polygonFeature.setStyle(polygonStyle)
    })
}

const handleCWideDots = (data) => {
    resetBeamSelection()
    const source = getLayerSourceById('wideDots')
    if (!source) return
    const polygons = source.getFeatures().filter((f) => f.getGeometry().getType() === 'Polygon')
    polygons.forEach((polygonFeature) => {
        const fd = polygonFeature.values_.data
        let polygonStyle = getPolygonStyle(fd?.type)
        if ((data || []).includes(fd?.spotBeamId)) polygonStyle = getPolygonStyle(3)
        polygonFeature.setStyle(polygonStyle)
    })
}

const getCWideDots = (data, number, satelliteId) => {
    if (!data || data.length === 0) {
        formMap.cWideDots = []
        handleCWideDots([])
        return
    }
    const list = resolveBeamIds(data, number, satelliteId, props.configInfo, 'regionalSpotBeamId')
    handleCWideDots(list)
    formMap.cWideDots = list
}

const getCNarrowDots = (data, number, satelliteId) => {
    if (!data || data.length === 0) {
        formMap.cNarrowDots = []
        handleCNarrowDots([])
        return
    }
    const list = resolveBeamIds(data, number, satelliteId, props.configInfo, 'narrowSpotBeamId')
    handleCNarrowDots(list)
    formMap.cNarrowDots = list
}

const getCNarrowDotsG = (data, number) => {
    if (!data || data.length === 0) return
    const list = (data || [])
        .slice()
        .sort((a, b) => a.distance - b.distance)
        .slice(0, number)
        .map((d) => d.spotBeamId)
    randomBeamG.value = list
    handleCNarrowDotsG(list)
}

const handleDots = (wideDots, narrowDots) => {
    const point =
        formMap.longitude && formMap.latitude
            ? fromLonLat([formMap.longitude, formMap.latitude])
            : null
    handleWideDots(point, wideDots)
    handleNarrowDots(point, narrowDots)
    const satelliteId = props.location?.satelliteId
    getCWideDots(wideDots, 2, satelliteId)
    getCNarrowDots(narrowDots, 3, satelliteId)
}

const handleDotsG = (narrowDots) => {
    const point =
        formMap.longitude && formMap.latitude
            ? fromLonLat([formMap.longitude, formMap.latitude])
            : null
    handleNarrowDotsG(point, narrowDots)
    getCNarrowDotsG(narrowDots, 3)
}

const handleWideDots = (point, wideDots) => {
    resetBeamSelection()
    const source = getLayerSourceById('wideDots')
    if (!source) return
    source.clear()
    ;(wideDots || []).forEach((wideDot) => {
        let polygonStyle = getPolygonStyle(wideDot?.type)
        if ((formMap.cWideDots || []).includes(wideDot?.spotBeamId)) polygonStyle = getPolygonStyle(3)
        createPolygon(source, polygonStyle, point, wideDot)
    })
    sortBeamsByDistance(wideDots)
}

const handleNarrowDots = (point, narrowDots) => {
    resetBeamSelection()
    const source = getLayerSourceById('narrowDots')
    if (!source) return
    source.clear()
    ;(narrowDots || []).forEach((narrowDot) => {
        let polygonStyle = getPolygonStyle(narrowDot?.type)
        if ((formMap.cNarrowDots || []).includes(narrowDot?.spotBeamId)) polygonStyle = getPolygonStyle(4)
        const isSelected = SPECIAL_BEAMS_B.includes(narrowDot.spotBeamId)
        polygonStyle.fill_.color_ = isSelected ? 'rgba(84, 112, 198,.4)' : polygonStyle.fill_.color_
        createPolygon(source, polygonStyle, point, narrowDot)
    })
    sortBeamsByDistance(narrowDots)
}

const handleNarrowDotsG = (point, narrowDots) => {
    resetBeamSelection()
    const source = getLayerSourceById('narrowDotsG')
    if (!source) return
    source.clear()
    ;(narrowDots || []).forEach((narrowDot) => {
        let polygonStyle = getPolygonStyle('G')
        if ((formMap.cNarrowDots || []).includes(narrowDot?.spotBeamId)) polygonStyle = getPolygonStyle(4)
        const isSelected = SPECIAL_BEAMS_G.includes(narrowDot.spotBeamId)
        polygonStyle.fill_.color_ = isSelected ? 'rgba(252, 196, 36,0.4)' : polygonStyle.fill_.color_
        createPolygon(source, polygonStyle, point, narrowDot)
    })
    sortBeamsByDistance(narrowDots)
}

// 创建波束多边形 + 编号标签
const createPolygon = (source, polygonStyle, point, data) => {
    if (!source || !polygonStyle || !data) return
    const polygon = new Polygon([data.list])
    if (point) {
        const closestPoint = polygon.getClosestPoint(point)
        const isCovered = polygon.intersectsCoordinate(point)
        data.distance = isCovered ? 0 : getDistance(toLonLat(point), toLonLat(closestPoint))
    }
    const polygonFeature = new Feature({ geometry: polygon, data })
    polygonFeature.setStyle(polygonStyle)
    source.addFeature(polygonFeature)

    const interiorPoint = polygonFeature.getGeometry().getInteriorPoint().getCoordinates()
    const labelFeature = new Feature({ geometry: new Point(interiorPoint), data })
    labelFeature.setStyle(
        new Style({
            text: new Text({
                font: '24px Calibri,sans-serif',
                text: data?.spotBeamId?.toString(),
                stroke: new Stroke({ color: 'black', width: 3 }),
                fill: new Fill({ color: data?.type === 1 ? 'deepskyblue' : 'greenyellow' }),
            }),
        })
    )
    source.addFeature(labelFeature)
}

// ============================================================================
// 波束点击选中
// ============================================================================
const clearBeamHighlight = () => {
    if (selectedBeamFeature && selectedBeamBaseStyle) {
        selectedBeamFeature.setStyle(selectedBeamBaseStyle)
    }
    selectedBeamFeature = null
    selectedBeamBaseStyle = null
}

// 波束重新着色 / 重绘后，选中态引用已失效，仅清理引用不回写旧样式
const resetBeamSelection = () => {
    selectedBeamFeature = null
    selectedBeamBaseStyle = null
}

// 通过 spotBeamId 找到对应的多边形要素（点击编号标签时也能高亮到面）
const findBeamPolygon = (spotBeamId) => {
    for (const layerId of ['wideDots', 'narrowDots', 'narrowDotsG']) {
        const source = getLayerSourceById(layerId)
        if (!source) continue
        const found = source
            .getFeatures()
            .find(
                (f) =>
                    f.getGeometry()?.getType() === 'Polygon' &&
                    f.values_?.data?.spotBeamId === spotBeamId
            )
        if (found) return found
    }
    return null
}

const highlightBeam = (feature) => {
    if (selectedBeamFeature === feature) return
    clearBeamHighlight()
    const baseStyle = feature.getStyle()
    if (!baseStyle) return
    selectedBeamFeature = feature
    selectedBeamBaseStyle = baseStyle
    const highlightStyle = baseStyle.clone()
    highlightStyle.setStroke(new Stroke({ color: '#FFD700', width: 5 }))
    highlightStyle.setZIndex(999)
    feature.setStyle(highlightStyle)
}

// ============================================================================
// 地图初始化
// ============================================================================
const popupOverlay = () => {
    const overlay = new Overlay({
        element: popupRef.value,
        // 弹窗锚点：以底部中点对齐要素坐标，避免 CSS 与 Overlay 定位互相干扰
        positioning: 'bottom-center',
        offset: [0, -12],
        autoPan: { animation: { duration: 250 } },
    })
    olPopup.value = overlay
    return overlay
}

function initMap() {
    if (map) return

    map = new Map({
        target: mapRef.value,
        layers: [
            createTileLayer(props.tileUrl),
            ...createNamedVectorLayers(),
        ],
        overlays: [popupOverlay()],
        view: new View({
            center: fromLonLat(props.center),
            zoom: props.zoom,
        }),
    })

    if (props.showLayerSwitcher) {
        map.addControl(new LayerSwitcher({ activationMode: 'click', reverse: false }))
    }

    map.getViewport().addEventListener('contextmenu', (e) => e.preventDefault())

    // 左键：优先选中标记，其次选中波束多边形
    map.on('click', (evt) => {
        // 测距 / 坐标拾取激活期间不处理波束点选，避免两边抢点击事件
        if (map.get('coordToolActive')) return
        // 网络注册完成后锁定卫星 / 波束选择（仍可右键查看详情）
        if (!props.selectable) return

        // 卫星图标优先命中：图标锚点在底部，默认按点要素精确命中很难点到，
        // 这里单独放大命中容差（约 44px 直径），点到图标范围内即可切换卫星
        let hitSatellite = null
        map.forEachFeatureAtPixel(
            evt.pixel,
            (f) => {
                const item = f.get('data')
                const isSatellite = item && isNull(item.spotBeamId) && !isNull(item.satelliteId ?? item.id) && item.location
                if (!isSatellite) return false
                hitSatellite = item
                return true
            },
            { hitTolerance: 22 }
        )
        if (hitSatellite) {
            switchSatellite(hitSatellite)
            return
        }

        closePopup()

        // 窄点波束不响应点击：即使命中也不改变当前选中态，直接忽略本次点击
        const hitData = map.forEachFeatureAtPixel(evt.pixel, (f) => f)?.get('data')
        if (hitData && !isNull(hitData.spotBeamId) && (hitData.beamType ?? hitData.type) !== 1) return

        const feature = map.forEachFeatureAtPixel(evt.pixel, (f) => f)
        if (!feature) {
            clearBeamHighlight()
            // 点空白处清空外部选中态（如面板上的波束胶囊）
            emit('beam-click', null)
            return
        }

        // 1. 波束多边形（宽点 / 窄点 / GSPS 图层共用 data 属性）
        const beam = feature.get('data')
        if (beam && !isNull(beam.spotBeamId)) {
            const isPolygon = feature.getGeometry()?.getType() === 'Polygon'
            const target = isPolygon ? feature : findBeamPolygon(beam.spotBeamId)
            if (target) highlightBeam(target)
            const lonLat = toLonLat(evt.coordinate)
            emit('beam-click', {
                data: beam,
                spotBeamId: beam.spotBeamId,
                beamType: beam.beamType ?? beam.type,
                type: beam.type ?? beam.beamType,
                lng: lonLat[0],
                lat: lonLat[1],
                pixel: evt.pixel,
                feature,
            })
            return
        }

        // 2. 卫星图标（无 spotBeamId、有卫星标识与轨道位置）：点击切换当前卫星
        if (beam && isNull(beam.spotBeamId) && !isNull(beam.satelliteId ?? beam.id) && beam.location) {
            switchSatellite(beam)
            return
        }

        clearBeamHighlight()
    })

    // 悬停手型
    map.on('pointermove', (evt) => {
        if (map.get('coordToolActive')) return
        const target = map.getTargetElement()
        // 选择被锁定时光标保持默认，避免误导用户可点选
        if (!props.selectable) {
            if (target) target.style.cursor = 'default'
            return
        }
        const feature = map.forEachFeatureAtPixel(evt.pixel, (f) => f, { hitTolerance: 8 })
        const hoverData = feature?.get('data')
        // 窄点波束不可点选，悬停不显示手型
        const hoverNarrow = hoverData && !isNull(hoverData.spotBeamId) && (hoverData.beamType ?? hoverData.type) !== 1
        if (target) target.style.cursor = feature && !hoverNarrow ? 'pointer' : 'default'
    })

    // 右键：卫星 / 波束详情
    map.on('pointerdown', (e) => {
        if (e.originalEvent.button !== 2) return
        if (map.get('coordToolActive')) return
        const feature = map.forEachFeatureAtPixel(e.pixel, (f) => f)

        checkFeature = feature || {}
        formPopup.type = ''
        if (!feature) {
            closePopup()
            restartIconColor()
            return
        }

        const data = feature.values_?.data
        const geometry = feature.getGeometry()
        if (!geometry) return
        const type = geometry.getType()
        const spotBeamId = data?.spotBeamId
        // 兼容两种数据结构：satelliteId 或 id（模拟数据里卫星标识叫 id）
        const satelliteId = data?.satelliteId ?? data?.id
        const userId = data?.userId

        if (satelliteId) {
            formPopup.type = 1
            formPopup.title = '卫星'
            formPopup.satelliteId = data?.satelliteId
            formPopup.satelliteName = data?.name
            formPopup.location = data?.location
            formPopup.primaryFreq = data?.frequency
            formPopup.receiveFreq = data?.receiveFreq
            formPopup.alternateFreq = data?.alternateFreq
        }

        if (spotBeamId && !userId) {
            formPopup.type = 3
            formPopup.title = '波束信息'
            const beamType = data?.type
            if (beamType === 1) {
                formPopup.spotBeamLabel = '宽点波束'
                formPopup.lBandFreq = data?.fwdFreq
                formPopup.registerFreq = data?.retFreq
            } else {
                formPopup.spotBeamLabel = '窄点波束'
                const freqs = getBeamFreqs(formMap.channelData, spotBeamId)
                formPopup.lBandFreq = freqs?.lBandFreq
                formPopup.registerFreq = freqs?.registerFreq
            }
            formPopup.spotBeamId = spotBeamId
            formPopup.userNumber = data?.userNumber ?? data?.userNum ?? data?.userCount ?? 0
        }

        if (!formPopup.type) return

        let coordinate = null
        if (type === 'Polygon') coordinate = geometry.getInteriorPoint().getCoordinates()
        if (type === 'Point') coordinate = geometry.getCoordinates()
        if (coordinate) olPopup.value.setPosition(coordinate)
    })

    // 容器尺寸变化时自适应（嵌入 Tab / 弹窗场景必要）
    if (typeof ResizeObserver !== 'undefined' && mapRef.value) {
        resizeObserver = new ResizeObserver(() => {
            if (map) map.updateSize()
        })
        resizeObserver.observe(mapRef.value)
    }
}

// ============================================================================
// 数据监听
// ============================================================================
watch(
    () => props.spotBeamDataB,
    (value) => {
        if (value && value.length) applySpotBeamDataB(value)
    },
    { immediate: true }
)

watch(
    () => props.spotBeamDataG,
    (value) => {
        if (value && value.length) applySpotBeamDataG(value)
    },
    { immediate: true }
)

watch(
    () => props.channelData,
    (value) => {
        formMap.channelData = value || []
    },
    { deep: true, immediate: true }
)

watch([() => formMap.wideDots, () => formMap.narrowDots], (value) => {
    handleDots(value[0] || [], value[1] || [])
})

watch(
    () => formMap.narrowDotsG,
    (value) => {
        if (value && value.length) {
            handleDotsG(value.filter((t) => t.list.length))
        }
    }
)

watch(
    [() => props.satelliteList, () => props.location],
    ([satellites, location]) => {
        if (!map) return
        nextTick(() => {
            handleSatelliteLocation(location?.satelliteId, satellites || [])
            handleDeviceLocation(location?.longitude, location?.latitude)
            formMap.longitude = location?.longitude
            formMap.latitude = location?.latitude
        })
    },
    { immediate: true, deep: true }
)

// ============================================================================
// 生命周期 & 对外 API
// ============================================================================

// 坐标拾取工具需要等地图实例就绪后再挂载，这里用 ref 存一份
const olMap = ref(null)

onMounted(() => {
    initMap()
    olMap.value = map
    // 数据在挂载前已到达时补绘一次（监听器在 map 就绪前会直接返回）
    if (formMap.wideDots.length || formMap.narrowDots.length) {
        handleDots(formMap.wideDots, formMap.narrowDots)
    }
    if (formMap.narrowDotsG.length) {
        handleDotsG(formMap.narrowDotsG.filter((t) => t.list.length))
    }
    nextTick(() => {
        handleSatelliteLocation(props.location?.satelliteId, props.satelliteList || [])
        handleDeviceLocation(props.location?.longitude, props.location?.latitude)
    })
})

onBeforeUnmount(() => {
    if (fitTimer) clearTimeout(fitTimer)
    if (resizeObserver) {
        resizeObserver.disconnect()
        resizeObserver = null
    }
    if (map) {
        olMap.value = null
        map.getView().cancelAnimations()
        map.setTarget(null)
        map = null
    }
})
</script>

<style scoped>
.ol-map-widget {
    flex: 1;
    position: relative;
    width: 100%;
    background: #e9edf4;
    overflow: hidden;
}

.ol-map-canvas {
    width: 100%;
    height: 100%;
}

/* ---------- 右键详情弹窗 ---------- */
.ol-popup {
    position: absolute;
    box-shadow: 0 1px 4px rgba(0, 0, 0, 0.2);
    padding: 15px;
    border-radius: 10px;
    background: #ffffff;
    min-width: 260px;
    box-sizing: border-box;
    /* 初始不显示，由 Overlay.setPosition 控制显隐 */
    visibility: visible;
}

.ol-popup .drop-ev {
    width: 190px;
    height: 55px;
    position: absolute;
    top: 0;
    left: 0;
    cursor: grab;
}

.ol-popup .popup-extra {
    display: flex;
    align-items: center;
}

.ol-popup .popup-close {
    margin-left: 5px;
    cursor: pointer;
}
</style>

<!-- 图层切换控件由 ol-layerswitcher 动态创建（根节点 class 是 .layer-switcher，不是 .ol-layerswitcher），
     需非 scoped 样式才能命中，统一到系统主题令牌 -->
<style>
.ol-map-widget .layer-switcher .panel {
    margin: 0;
    background: var(--panel-bg, #e9f1f8);
    border: 1px solid var(--border-color, #9fb9ce);
    border-radius: var(--radius, 3px);
    box-shadow: var(--shadow-panel);
    padding: 6px 10px;
    color: var(--text-sub, #16232e);
}

.ol-map-widget .layer-switcher .panel ul {
    margin: 0;
    padding: 0;
}

.ol-map-widget .layer-switcher .panel li.layer {
    list-style: none;
    line-height: 1.9;
}

.ol-map-widget .layer-switcher .panel label {
    display: flex;
    align-items: center;
    gap: 6px;
    line-height: 1.9;
    color: var(--text-sub, #16232e);
    font-size: 11px;
    cursor: pointer;
}

.ol-map-widget .layer-switcher .panel input[type='checkbox'] {
    flex: none;
    width: 13px;
    height: 13px;
    margin: 0;
    accent-color: var(--brand-color, #0d6f96);
    cursor: pointer;
}

/* 控件按钮统一主题：库对右上角收起按钮用了 .shown.layer-switcher-activation-mode-click > button
   （优先级 0,4,1）设置 #eee 底色，这里用同等选择器覆盖，避免"只改一半" */
.ol-map-widget .layer-switcher button,
.ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click > button {
    background-color: var(--panel-bg, #e9f1f8);
    color: var(--text-sub, #16232e);
    border: 1px solid var(--border-color, #9fb9ce);
    border-radius: var(--radius-sm, 2px);
}

.ol-map-widget .layer-switcher button:focus,
.ol-map-widget .layer-switcher button:hover,
.ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click > button:focus,
.ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click > button:hover {
    background-color: var(--panel-bg, #e9f1f8);
    color: var(--brand-color, #0d6f96);
    border-color: var(--brand-color, #0d6f96);
}

/* dist 版样式把收起按钮放到面板左侧（容器 padding-left:34px + 按钮 left:0），
   按钮与面板高度不一致时看着是"歪"的；这里改成按钮堆叠在面板正上方并右对齐 */
.ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click {
    padding-left: 0;
    gap: 4px;
}

.ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click > button {
    position: static;
    left: auto;
    right: auto;
    float: none;
    align-self: flex-end;
    display: grid;
    place-items: center;
    width: 26px;
    height: 26px;
    margin: 0;
    border: 1px solid var(--border-color, #9fb9ce);
    border-radius: var(--radius-sm, 2px);
    background-color: var(--panel-bg, #e9f1f8);
    color: var(--text-sub, #16232e);
    font-size: 13px;
    line-height: 1;
}

/* 暗色主题：库的按钮图标与「»」都是黑色位图 / 黑字，先铺白底再整体反相，
   得到"深色按钮 + 浅色图标文字"，与暗色面板一致且始终可见 */
html.dark-theme .ol-map-widget .layer-switcher button,
html.dark-theme .ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click > button {
    background-color: #ffffff;
    border-color: #ffffff;
    color: #05161f;
    filter: invert(1) hue-rotate(180deg);
}

html.dark-theme .ol-map-widget .layer-switcher button:focus,
html.dark-theme .ol-map-widget .layer-switcher button:hover,
html.dark-theme .ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click > button:focus,
html.dark-theme .ol-map-widget .layer-switcher.shown.layer-switcher-activation-mode-click > button:hover {
    background-color: #ffffff;
    border-color: #ffffff;
    color: #05161f;
}
</style>
