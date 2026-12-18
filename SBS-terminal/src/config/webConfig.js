/**
 * 前端运行时配置读取（地图相关）
 * ---------------------------------------------------------------------------
 * 配置由 public/config/web.js 在应用启动前注入到 window.apiConfig：
 *   mapTileUrl                      完整瓦片模板（含 {z}/{x}/{y} 占位符）
 *   mapUrlV                         旧版瓦片前缀（自动补 /{z}/{x}/{y}.png）
 *   mapWsUrl / spotBeamWsUrl /      地图相关 WebSocket 地址（预留，当前地图组件未建连）
 *   satelliteWsUrl / targetWsUrl
 */

/** 兜底瓦片模板：运行时配置缺失时使用 */
const FALLBACK_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'

const getApiConfig = () => (typeof window === 'undefined' ? {} : window.apiConfig || {})

/**
 * 获取底图瓦片模板
 * 优先完整模板 mapTileUrl，其次旧版前缀 mapUrlV，最后使用兜底瓦片服务
 */
export function getMapTileUrl() {
  const config = getApiConfig()
  const template = String(config.mapTileUrl || '').trim()
  if (template) {
    return template.includes('{z}') ? template : `${template.replace(/\/+$/, '')}/{z}/{x}/{y}.png`
  }
  const prefix = String(config.mapUrlV || '').trim()
  if (prefix) return `${prefix.replace(/\/+$/, '')}/{z}/{x}/{y}.png`
  return FALLBACK_TILE_URL
}

/** 地图相关 WebSocket 地址（供后续实时推送使用，当前不建立连接） */
export function getMapSocketUrls() {
  const config = getApiConfig()
  return {
    map: config.mapWsUrl || '',
    spotBeam: config.spotBeamWsUrl || '',
    satellite: config.satelliteWsUrl || '',
    target: config.targetWsUrl || '',
  }
}
