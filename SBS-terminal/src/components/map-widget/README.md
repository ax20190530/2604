# map-widget 地图组件使用说明

Vue 3 + OpenLayers 的卫星覆盖地图组件，用于展示**卫星位置、点波束覆盖区、目标位置、设备位置**，并内置**测距 / 坐标拾取 / 坐标记录**工具。

整个 `map-widget` 目录可整体复制到其它项目复用，不依赖本项目业务代码。

---

## 1. 目录结构

```
map-widget/
├── OpenLayersMap.vue     地图主组件（卫星 / 波束 / 目标 / 设备 + 图层切换 + 右键详情）
├── MapCoordTools.vue     坐标工具（测距 / 坐标拾取 / 坐标记录），由主组件自动挂载
├── assets/
│   ├── satellite.svg     卫星图标（白色填充，可按需着色）
│   └── dingwei.png       设备图标
└── README.md             本文档
```

## 2. 依赖

| 依赖 | 版本 | 用途 |
| --- | --- | --- |
| `vue` | 3.4+ | 组件框架（`<script setup>`） |
| `ol` | 9.x / 10.x | OpenLayers 地图内核 |
| `ol-layerswitcher` | 3.x+ | 右上角图层切换控件 |
| `element-plus` | 2.x | 右键详情弹窗使用 `el-descriptions` / `el-icon` |

Element Plus 需在入口注册 `ElDescriptions`、`ElDescriptionsItem`、`ElIcon` 及其样式（本项目的注册见 `src/main.js`）。

## 3. 快速开始

```vue
<template>
  <div style="height: 520px">
    <OpenLayersMap
      :satellite-list="satellites"
      :spot-beam-data-b="spotBeamsB"
      :spot-beam-data-g="spotBeamsG"
      :location="device"
      :selectable="registration !== 'ready'"
      height="100%"
      @beam-click="onBeamClick"
      @satellite-click="onSatelliteClick"
    />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import OpenLayersMap from '@/components/map-widget/OpenLayersMap.vue'

const satellites = ref([])
const spotBeamsB = ref([])
const spotBeamsG = ref([])
const device = ref({})

function onBeamClick(payload) {
  // payload 为 null 表示点击空白处或切换了卫星
  console.log('当前波束', payload?.spotBeamId)
}

function onSatelliteClick(satellite) {
  console.log('当前卫星', satellite?.name)
}
</script>
```

组件高度由外层容器决定：给容器一个确定高度，或通过 `height` 属性传 `520px` / `100%`。

## 4. Props

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `satelliteList` | Array | `[]` | 卫星列表，字段见 §6.1 |
| `spotBeamDataB` | Array | `[]` | B 体制（BGAN）点波束，字段见 §6.2 |
| `spotBeamDataG` | Array | `[]` | G 体制（GSPS）点波束，字段同 §6.2 |
| `location` | Object | `{}` | 设备（地球站）位置 `{ longitude, latitude, satelliteId }`，`satelliteId` 决定初始选中的卫星 |
| `configInfo` | Object | `{}` | 控守配置 `{ satelliteId, narrowSpotBeamId, regionalSpotBeamId }`，配置优先于"最近 N 个"兜底策略 |
| `channelData` | Array | `[]` | 通道频率 `[{ bearType, spotBeamId, frequency }]`，用于右键窄点波束详情里的频率 |
| `selectable` | Boolean | `true` | 是否允许点选卫星 / 波束；注册完成后由宿主置 `false` 锁定选择 |
| `height` | String | `'100%'` | 组件高度 |
| `tileUrl` | String | `https://tile.openstreetmap.org` | 瓦片服务地址（不含 `/{z}/{x}/{y}.png`） |
| `satelliteIconUrl` | String | 内置 `satellite.svg` | 卫星图标地址；资源缺失时自动回退 Canvas 绘制图标 |
| `deviceIconUrl` | String | 内置 `dingwei.png` | 设备图标地址 |
| `autoFitView` | Boolean | `true` | 首次拿到卫星 / 设备坐标后自动缩放视野以包含它们 |
| `center` | Array | `[121.06, 30.67]` | 初始中心 `[lng, lat]`（无数据时生效） |
| `zoom` | Number | `4` | 初始层级 |
| `showLayerSwitcher` | Boolean | `true` | 是否显示右上角图层切换控件 |

组件**不提供对外方法**（无 `defineExpose`），所有交互通过 props / emits 完成。

## 5. 事件

### `beam-click`

点击波束多边形时触发：

```js
{
  data,        // 波束原始解析对象
  spotBeamId,  // 波束号
  beamType,    // 1 = 区域（宽点）波束，2 = 窄点波束
  type,        // 与 beamType 同值，兼容旧字段
  lng, lat,    // 点击位置经纬度
  pixel,       // 屏幕像素坐标
  feature      // ol/Feature
}
```

点击空白处、或点击卫星切换卫星时，payload 为 `null`。

### `satellite-click`

点击卫星图标时触发，参数为该卫星对象（已合并解析出的 `longitude` / `latitude`）。点击卫星会同时把波束图层切换为该卫星的数据。

## 6. 数据结构

### 6.1 卫星

```js
{
  id: 5,                    // 或 satelliteId，二者取其一
  name: 'Asia-Pacific (4-F2)',
  location: '143.5E',       // 轨道经度字符串，也支持 longitude / lng 数值字段
  frequency: 1537485000,
  bearing: 111.084,
  elevation: 16.237,
  isUse: 1,
  track: '111'
}
```

- 纬度取 `latitude` 或 `lat`，经度优先 `longitude` / `lng` 等数值字段，缺省时解析 `location` 字符串（支持 `143.5E`、`98.0W` 形式）。
- `location` 非空是"点击可切换卫星"的判定条件之一。

### 6.2 点波束

```js
{
  spotBeamId: 1,
  satelliteId: 5,
  beamType: 1,              // 1 = 区域（宽点）波束，2 = 窄点波束
  position: '[[12,-140],[24,-141],[35,-143]]',  // [lat, lon] 数组串
  fwdFreq: '[1532275000]',  // 前向频率，JSON 数组串
  retFreq: null             // 返回频率
}
```

- `position` 中每项为 `[lat, lon]`，组件内部转换为 OpenLayers 投影坐标绘制多边形。
- `beamType = 1` 进 BGAN 区域波束图层，`beamType = 2` 进窄点波束图层。
- 波束按 `satelliteId` 过滤：只渲染当前选中卫星的波束；没有 `satelliteId` 的数据视为通用数据。

## 7. 图层

右上角图层切换控件按以下顺序列出（`showLayerSwitcher` 控制显隐）：

| 图层 | 初始可见 | 说明 |
| --- | --- | --- |
| BGAN区域波束覆盖图 | 是 | `beamType = 1` 的 B 体制波束 |
| BGAN窄点波束覆盖图 | 否 | `beamType = 2` 的 B 体制波束 + 全部 G 体制波束 |

目标位置 / 设备位置 / 卫星位置三个业务图层只负责渲染（依次为目标标记、地球站图标、卫星图标），不设 `title`，因此不出现在切换面板。
测距 / 坐标拾取 / 坐标记录三个辅助图层同样不设 `title`，由坐标工具按钮控制显隐。

## 8. 交互行为

| 操作 | 效果 |
| --- | --- |
| 左键点击卫星图标 | 切换当前卫星，重绘该卫星的波束，派发 `satellite-click`，同时派发 `beam-click(null)` 清空外部选中态 |
| 左键点击区域波束多边形 | 高亮该波束，派发 `beam-click` |
| 左键点击窄点波束 | 不响应（不选中、不清空当前选中），悬停也不显示手型 |
| 左键点击空白 | 取消波束高亮，派发 `beam-click(null)` |
| 右键卫星 / 波束 | 弹出详情：卫星显示名称、位置、主备频率；波束显示波束号、类型、前向/返回频率 |
| 悬停 | 可点击要素时光标变 `pointer` |

细节：

- 卫星点击使用 22px 命中容差（图标锚点在底部，避免"点不中"），悬停判定为 8px。
- 当前卫星图标放大显示（scale 0.3），其它卫星 0.25。
- `selectable = false` 时左键点击不再切换卫星 / 选中波束，光标保持默认；右键详情、图层切换、坐标工具仍可用。

## 9. 坐标工具（MapCoordTools）

组件内部自动挂载，位于地图左上角，三态互斥：

| 功能 | 操作 |
| --- | --- |
| 测距 | 连续点击打点，实时显示分段距离与总距离；**双击结束测距**（保留已画点位与结果）；可切换小数/度分秒展示 |
| 坐标拾取 | 点击地图拾取经纬度，支持手动输入经纬度定位，结果可一键记录 |
| 坐标记录 | 保存拾取的坐标点，支持逐条删除与导出 CSV |

测距 / 拾取激活时会给地图打 `coordToolActive` 标记，主组件据此暂停波束点选与右键详情，避免事件冲突。

## 10. 数据来源与联调

本项目数据全部来自后台，前端不再内置模拟数据：

```js
// GET /api/map/overview
{
  device:       { longitude, latitude, satelliteId, ... },  // → props.location
  satellites:   [ ... ],                                    // → props.satelliteList
  spotBeamsB:   [ ... ],                                    // → props.spotBeamDataB
  spotBeamsG:   [ ... ]                                     // → props.spotBeamDataG
}
```

调用示例见 `src/components/MapPanel.vue`：登录后 `onMounted` 拉取数据，加载中显示转圈，失败显示错误与"重试"。

## 11. 样式与主题

- 组件样式使用项目 CSS 变量：`--panel-bg`、`--border-color`、`--text-main`、`--text-sub`、`--brand-color`、`--radius`、`--shadow-panel` 等，接入暗色主题只需在根节点加 `dark-theme` 类（本项目为 `html.dark-theme`）。
- 图层切换控件由 `ol-layerswitcher` 运行期动态生成（根节点 class 为 `.layer-switcher`），因此组件末尾有一段**非 scoped** 样式，统一面板底色、文字、复选框品牌色与按钮主题；若目标项目不用该控件，可连同样式一并删除。
- 组件内 `<style scoped>` 只覆盖地图容器、右键弹窗与图层控件相关样式，不污染全局。

## 12. 注意事项

1. 组件已移除表格标记、框选、工具栏、对外方法等未使用能力，仅保留卫星 / 波束 / 目标 / 设备渲染与坐标工具。
2. `tileUrl` 使用在线瓦片，若目标环境无外网，请替换为内网瓦片地址或通过代理转发。
3. 卫星图标探测失败会回退 Canvas 绘制，无需额外配置；若使用自己的图标，注意图片需支持 `crossOrigin`。
4. 切换卫星时只重绘该卫星的波束；若要在地图上同时展示多颗卫星的波束，需要自行调整 `satelliteId` 过滤逻辑。
