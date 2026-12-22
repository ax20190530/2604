const TOKEN_KEY = 'bs-console-token'
const ACCOUNT_KEY = 'bs-console-account'

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export function getAccount() {
  return localStorage.getItem(ACCOUNT_KEY) || ''
}

export function saveSession(token, account) {
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(ACCOUNT_KEY, account)
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(ACCOUNT_KEY)
}

async function request(path, { method = 'GET', body, auth = true } = {}) {
  const headers = { 'Content-Type': 'application/json' }
  if (auth) {
    const token = getToken()
    if (token) headers.Authorization = `Bearer ${token}`
  }
  const response = await fetch(`/api${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  if (response.status === 401 && auth) {
    clearSession()
    throw new Error('未登录或登录已过期，请重新登录')
  }
  const text = await response.text()
  let data = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch (e) {
      data = text
    }
  }
  if (!response.ok) {
    throw new Error((data && data.message) || `请求失败（HTTP ${response.status}）`)
  }
  return data
}

export const api = {
  login: (account, password) => request('/auth/login', { method: 'POST', body: { account, password }, auth: false }),
  logout: () => request('/auth/logout', { method: 'POST' }),
  overview: () => request('/overview'),
  terminals: () => request('/terminals'),
  registrations: () => request('/registrations'),
  calls: () => request('/calls'),
  dial: (account, number) => request('/calls/dial', { method: 'POST', body: { account, number } }),
  hangup: (id) => request(`/calls/${id}/hangup`, { method: 'POST' }),
  sms: () => request('/sms'),
  sendSms: (account, peer, body) => request('/sms/send', { method: 'POST', body: { account, peer, body } }),
  dataSessions: () => request('/data-sessions'),
  mapOverview: () => request('/map/overview'),
  situation: () => request('/situation'),
  resources: () => request('/resources'),
  timeline: (account) => request(`/terminals/${encodeURIComponent(account)}/timeline`),
  releaseTerminal: (account) => request(`/terminals/${encodeURIComponent(account)}/release`, { method: 'POST' }),
  alarms: (status) => request(`/alarms${status ? `?status=${encodeURIComponent(status)}` : ''}`),
  ackAlarm: (id) => request(`/alarms/${id}/ack`, { method: 'POST' }),
  ackAllAlarms: () => request('/alarms/ack-all', { method: 'POST' }),
  operationLogs: () => request('/operation-logs'),
  recentEvents: (limit = 30) => request(`/events/recent?limit=${limit}`),
  approvals: (status) => request(`/approvals${status ? `?status=${encodeURIComponent(status)}` : ''}`),
  approve: (id, remark) => request(`/approvals/${id}/approve`, { method: 'POST', body: { remark } }),
  reject: (id, reason) => request(`/approvals/${id}/reject`, { method: 'POST', body: { reason } }),
  approvalSettings: () => request('/approval-settings'),
  updateApprovalSetting: (bizType, autoApprove) =>
    request(`/approval-settings/${encodeURIComponent(bizType)}`, { method: 'PUT', body: { autoApprove } }),
  recharge: (account, amount) =>
    request(`/terminals/${encodeURIComponent(account)}/recharge`, { method: 'POST', body: { amount } }),
  balanceLogs: (account) => request(`/terminals/${encodeURIComponent(account)}/balance-logs`)
}
