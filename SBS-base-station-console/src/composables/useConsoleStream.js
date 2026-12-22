import { reactive } from 'vue'
import { getToken } from '../api/client'

/** 操作台实时通道共享状态：各面板监听 version 变化刷新数据，不直接依赖 WebSocket 细节。 */
export const streamState = reactive({
  connected: false,
  reconnecting: false,
  version: 0,
  lastEvent: null,
  events: []
})

let socket = null
let retryTimer = null
let manualClose = false

function streamUrl(token) {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/console-events?token=${encodeURIComponent(token)}`
}

function scheduleReconnect() {
  if (manualClose || !getToken()) {
    streamState.connected = false
    streamState.reconnecting = false
    return
  }
  streamState.connected = false
  streamState.reconnecting = true
  if (retryTimer) clearTimeout(retryTimer)
  retryTimer = setTimeout(() => {
    retryTimer = null
    if (!manualClose && getToken()) openSocket()
  }, 2000)
}

function openSocket() {
  const token = getToken()
  if (!token) return
  if (socket && (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) return
  manualClose = false
  try {
    socket = new WebSocket(streamUrl(token))
  } catch (e) {
    scheduleReconnect()
    return
  }
  socket.onopen = () => {
    streamState.connected = true
    streamState.reconnecting = false
  }
  socket.onmessage = (event) => {
    let payload = null
    try {
      payload = JSON.parse(event.data)
    } catch (e) {
      payload = { type: 'message', title: String(event.data) }
    }
    if (payload && payload.type === 'console.ready') {
      streamState.connected = true
      return
    }
    streamState.lastEvent = payload
    streamState.events = [payload, ...streamState.events].slice(0, 60)
    streamState.version += 1
  }
  socket.onclose = (event) => {
    streamState.connected = false
    socket = null
    if (event && event.code === 1008) {
      manualClose = true
      streamState.reconnecting = false
      return
    }
    scheduleReconnect()
  }
  socket.onerror = () => {
    // 断线统一由 onclose 触发重连
  }
}

/** 登录成功后调用：建立实时通道（已连接时不会重复建立）。 */
export function connectConsoleStream() {
  if (!getToken()) return
  manualClose = false
  openSocket()
}

/** 退出登录时调用：主动断开并停止重连。 */
export function closeConsoleStream() {
  manualClose = true
  if (retryTimer) {
    clearTimeout(retryTimer)
    retryTimer = null
  }
  if (socket) {
    try {
      socket.close()
    } catch (e) {
      // 忽略关闭异常
    }
    socket = null
  }
  streamState.connected = false
  streamState.reconnecting = false
  streamState.version = 0
  streamState.lastEvent = null
  streamState.events = []
}
