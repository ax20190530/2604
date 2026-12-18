const TOKEN_KEY = 'jtrs-token'

// 统一走同源相对路径，由 Vite 代理转发到后台，避免用局域网 IP 访问时触发跨域
const BASE = import.meta.env.VITE_API_BASE || '/api'

export class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token) {
  if (token) localStorage.setItem(TOKEN_KEY, token)
  else localStorage.removeItem(TOKEN_KEY)
}

async function request(path, { method = 'GET', body, auth = true } = {}) {
  const headers = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const token = getToken()
  if (auth && token) headers.Authorization = `Bearer ${token}`

  let response
  try {
    response = await fetch(`${BASE}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
  } catch {
    throw new ApiError('无法连接后台服务，请确认服务已启动', 0)
  }

  if (response.status === 204) return null

  const text = await response.text()
  let data = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = null
    }
  }

  if (!response.ok) {
    throw new ApiError(data?.message || `请求失败（${response.status}）`, response.status)
  }
  return data
}

export const login = (account, password) =>
  request('/auth/login', { method: 'POST', body: { account, password }, auth: false })

export const logout = () => request('/auth/logout', { method: 'POST' })

export const getState = () => request('/state')

export const register = (failNext) => request('/registration', { method: 'POST', body: { failNext } })

/** 地图概览：卫星列表、B/G 体制点波束、终端位置 */
export const getMapOverview = () => request('/map/overview')

export const dial = (number) => request('/calls/dial', { method: 'POST', body: { number } })
export const answerCall = () => request('/calls/answer', { method: 'POST' })
export const rejectCall = () => request('/calls/reject', { method: 'POST' })
export const hangupCall = () => request('/calls/hangup', { method: 'POST' })

export const sendSms = (peer, body) => request('/sms/send', { method: 'POST', body: { peer, body } })
export const markSmsRead = (id) => request(`/sms/${id}/read`, { method: 'POST' })
export const markSmsUnread = (id) => request(`/sms/${id}/unread`, { method: 'POST' })
export const toggleSmsStar = (id) => request(`/sms/${id}/star`, { method: 'POST' })
export const deleteSms = (id) => request(`/sms/${id}`, { method: 'DELETE' })
export const readAllSms = () => request('/sms/read-all', { method: 'POST' })
export const clearAlarms = () => request('/alarms', { method: 'DELETE' })

export const connectRate = (rate) => request(`/data/${rate}/connect`, { method: 'POST' })
export const disconnectRate = (rate) => request(`/data/${rate}/disconnect`, { method: 'POST' })

export const saveSettings = (settings) => request('/settings', { method: 'PUT', body: settings })
export const getGps = () => request('/gps')
