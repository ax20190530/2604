/**
 * 前端运行时配置（部署后可直接修改本文件，无需重新打包）
 * ------------------------------------------------------------------
 * 由 index.html 在应用启动前加载，挂载到 window.apiConfig。
 * 环境切换优先级：URL 参数 ?env=online|intranet > localStorage['jtrs-map-env'] > 按访问域名自动判断
 *   自动判断规则：10.x / 192.168.x / 172.16~31.x / *.local 视为内网，其余视为线上
 * 手动切换示例：http://192.168.0.102:5173/?env=intranet
 *               http://192.168.0.102:5173/?env=online
 */
(function () {
  // ===== 线上（外网）地址 =====
  var online = {
    // 底图瓦片完整模板，必须包含 {x}{y}{z} 占位符
    mapTileUrl:
      'https://webrd0{1-4}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x={x}&y={y}&z={z}',
    // 旧版内网瓦片前缀写法（组件会自动拼接 /{z}/{x}/{y}.png），留空则不使用
    mapUrlV: '',
    // 卫星、波束、目标等地图 WebSocket 地址，留空表示不建立连接
    mapWsUrl: '',
    spotBeamWsUrl: '',
    satelliteWsUrl: '',
    targetWsUrl: ''
  }

  // ===== 内网地址 =====
  // 部署到内网时把下面几项换成内网瓦片服务 / WebSocket 服务的地址即可
  var intranet = {
    mapTileUrl: online.mapTileUrl, // TODO: 改成内网瓦片服务，例如 http://10.20.30.40:8080/tiles/{z}/{x}/{y}.png
    mapUrlV: '', // 例如 'http://10.20.30.40:8080/geoserver/gwc/service/tms/1.0.0/jtrs'
    mapWsUrl: '', // 例如 'ws://10.20.30.40:8080/ws/map'
    spotBeamWsUrl: '', // 例如 'ws://10.20.30.40:8080/ws/map/spot-beam'
    satelliteWsUrl: '', // 例如 'ws://10.20.30.40:8080/ws/map/satellite'
    targetWsUrl: '' // 例如 'ws://10.20.30.40:8080/ws/map/target'
  }

  var hosts = {
    online: '互联网',
    intranet: '内网'
  }

  var presets = {
    online: online,
    intranet: intranet
  }

  var params = new URLSearchParams(window.location.search)
  var override = params.get('env') || window.localStorage.getItem('jtrs-map-env')
  var env = override

  if (!presets[env]) {
    var host = window.location.hostname || ''
    var intranetPattern = /^(10\.|192\.168\.|172\.(1[6-9]|2[0-9]|3[01])\.)|\.local$/i
    env = intranetPattern.test(host) ? 'intranet' : 'online'
  }

  window.apiConfig = Object.assign(
    {
      env: env,
      envName: hosts[env] || env
    },
    presets[env]
  )
})()
