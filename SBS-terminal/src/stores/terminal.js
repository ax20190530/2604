import { computed, reactive } from 'vue'
import * as api from '../api/client'

export const voiceStates = { idle: '空闲', dialing: '拨号等待', incoming: '待接来电', active: '通话中' }
export const regStates = { idle: '未注册', pending: '注册中', ready: '已注册', failed: '注册失败' }
export const folders = { in: '收件箱', out: '已发送', star: '收藏' }
export const rateOptions = [16, 32, 64, 128, 256]

const DEMO_AUDIO = '/demo-voice.wav'

export const terminal = reactive({
  loggedIn: false,
  loggingIn: false,
  /** 登录相位：idle → verifying → success，供登录页展示"核验中 / 链路已建立" */
  loginPhase: 'idle',
  loginError: '',
  /** 启动阶段：恢复本地会话期间显示 loading，避免先闪登录页再跳主界面 */
  booting: true,
  operator: '',
  state: 'idle',
  number: '',
  peer: '',
  direction: '',
  startedAt: 0,
  sessionId: null,
  serverOffset: 0,
  dialTimeoutSeconds: 30,
  callRejectReason: '',
  lastRejectReason: '',
  audioName: '',
  audioSource: DEMO_AUDIO,
  audioArmed: false,
  registration: 'idle',
  failNext: false,
  syncTime: '',
  report: {},
  config: {},
  /** 地图上选中的卫星 / 波束，供网络注册面板展示（beamType 1 = 区域波束，2 = 窄点波束） */
  mapSelection: { satelliteId: null, satelliteName: '', beamType: null, spotBeamId: null },
  connectedRates: [],
  activity: [],
  alarms: [],
  sms: [],
  folder: 'in',
  selectedSmsId: null,
  draft: null,
  ledgerKind: '',
  ledgerDirection: '',
  ledgerQuery: '',
  panels: { reg: true, phone: false, sms: false, data: false },
  dialog: { type: null, recordId: null, smsId: null, settingsTab: 'sim' },
  toast: { visible: false, message: '' },
  clock: '',
  nowTs: Date.now(),
  syncing: false
})

/* ---------------- 时间与读数 ---------------- */
function timeString() {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23'
  }).formatToParts(new Date())
  const v = Object.fromEntries(parts.filter((x) => x.type !== 'literal').map((x) => [x.type, x.value]))
  return `${v.year}-${v.month}-${v.day} ${v.hour}:${v.minute}:${v.second}`
}

export const peerLabel = (peer) => ({ 9002: '指挥中心', 9003: '值守终端' })[peer] || peer

export function recordSummary(row) {
  if (row.type === '短信') {
    return row.body || terminal.sms.find((item) => item.peer === row.peer && item.box === 'in')?.body || '查看短信'
  }
  if (row.type === '电话') return row.duration ? `通话时长 ${row.duration}` : '查看通话'
  return row.status === '已断开' ? '会话已结束' : 'Streaming 数据连接'
}

/* ---------------- 计算属性 ---------------- */
export const unreadCount = computed(() => terminal.sms.filter((m) => m.box === 'in' && !m.read).length)

export const signalPercent = computed(() => {
  const base = Number(terminal.report.strengthPercent ?? 0)
  const value = base + 0.6 * Math.sin(terminal.nowTs / 5000)
  return Math.max(0, Math.min(100, Math.round(value * 10) / 10)).toFixed(1)
})

export const elapsed = computed(() => {
  if (terminal.state !== 'active' || !terminal.startedAt) return '00:00'
  const now = terminal.nowTs + terminal.serverOffset
  const seconds = Math.max(0, Math.floor((now - terminal.startedAt) / 1000))
  return [Math.floor(seconds / 60), seconds % 60].map((v) => String(v).padStart(2, '0')).join(':')
})

export const dialRemaining = computed(() => {
  if (terminal.state !== 'dialing' || !terminal.startedAt) return terminal.dialTimeoutSeconds
  const now = terminal.nowTs + terminal.serverOffset
  const deadline = terminal.startedAt + terminal.dialTimeoutSeconds * 1000
  return Math.max(0, Math.ceil((deadline - now) / 1000))
})

export const linkStatus = computed(
  () => `语音 ${voiceStates[terminal.state]} · 数据 ${terminal.connectedRates.length} 路`
)

export const filteredRecords = computed(() => {
  const query = terminal.ledgerQuery.trim()
  return terminal.activity.filter((row) => {
    if (terminal.ledgerKind && row.type !== terminal.ledgerKind) return false
    if (terminal.ledgerDirection && row.direction !== terminal.ledgerDirection) return false
    if (!query) return true
    const haystack = [row.time, row.type, row.direction, row.event, row.peer, peerLabel(row.peer), row.status, recordSummary(row)].join(' ')
    return haystack.includes(query)
  })
})

export const folderMessages = computed(() => {
  return terminal.sms.filter((m) => (terminal.folder === 'star' ? m.star : m.box === terminal.folder))
})

export const currentRecord = computed(() => terminal.activity.find((row) => row.id === terminal.dialog.recordId) || null)
export const currentSms = computed(() => terminal.sms.find((m) => m.id === terminal.dialog.smsId) || null)

export function reported(key) {
  return terminal.report[key] ?? '待上报'
}

/* ---------------- 服务端状态同步 ---------------- */
let player = null
let audioUrl = ''

function playAudio() {
  stopAudio()
  player = new Audio(terminal.audioSource || DEMO_AUDIO)
  player.loop = true
  player.play().catch(() => {})
}

function stopAudio() {
  if (player) {
    player.pause()
    player = null
  }
}

function applyState(state) {
  if (!state) return
  const previousReg = terminal.registration
  const previousVoice = terminal.state

  terminal.operator = state.operator || ''
  terminal.registration = state.registration?.status || 'idle'
  terminal.syncTime = state.registration?.syncTime || ''
  terminal.report = state.report || {}
  terminal.connectedRates = state.connectedRates || []
  terminal.activity = state.records || []
  terminal.alarms = state.alarms || []
  terminal.sms = state.sms || []
  terminal.config = state.settings || {}
  terminal.serverOffset = (state.serverTime || Date.now()) - Date.now()

  terminal.state = state.voice?.state || 'idle'
  terminal.peer = state.voice?.peer || ''
  terminal.direction = state.voice?.direction || ''
  terminal.startedAt = state.voice?.startedAt || 0
  terminal.sessionId = state.voice?.sessionRecordId ?? null
  terminal.dialTimeoutSeconds = state.voice?.dialTimeoutSeconds || 30
  terminal.nowTs = Date.now()

  const rejectReason = state.voice?.rejectReason || ''
  if (rejectReason) {
    if (rejectReason !== terminal.lastRejectReason) {
      terminal.lastRejectReason = rejectReason
      terminal.callRejectReason = rejectReason
      notify(`${rejectReason.startsWith('无人接听') ? '呼叫无人接听' : '呼叫被拒绝'}：${rejectReason}`)
    }
  } else {
    terminal.lastRejectReason = ''
    if (terminal.state !== 'idle') terminal.callRejectReason = ''
  }

  if (previousReg === 'pending' && terminal.registration === 'ready') notify('网络注册成功')
  if (previousReg === 'pending' && terminal.registration === 'failed') notify('注册失败，可重试')

  if (terminal.audioArmed && terminal.state !== 'active' && previousVoice === 'active') stopAudio()
}

function resetLocal() {
  stopAudio()
  terminal.loggedIn = false
  terminal.loggingIn = false
  terminal.loginPhase = 'idle'
  terminal.loginError = ''
  terminal.operator = ''
  terminal.state = 'idle'
  terminal.number = ''
  terminal.peer = ''
  terminal.direction = ''
  terminal.startedAt = 0
  terminal.sessionId = null
  terminal.serverOffset = 0
  terminal.dialTimeoutSeconds = 30
  terminal.callRejectReason = ''
  terminal.lastRejectReason = ''
  terminal.audioArmed = false
  terminal.registration = 'idle'
  terminal.failNext = false
  terminal.syncTime = ''
  terminal.report = {}
  terminal.config = {}
  terminal.mapSelection = { satelliteId: null, satelliteName: '', beamType: null, spotBeamId: null }
  terminal.connectedRates = []
  terminal.activity = []
  terminal.alarms = []
  terminal.sms = []
  terminal.folder = 'in'
  terminal.selectedSmsId = null
  terminal.draft = null
  terminal.ledgerKind = ''
  terminal.ledgerDirection = ''
  terminal.ledgerQuery = ''
  terminal.panels = { reg: true, phone: false, sms: false, data: false }
  terminal.dialog.type = null
  terminal.dialog.recordId = null
  terminal.dialog.smsId = null
}

function handleError(error) {
  if (error?.status === 401) {
    api.setToken(null)
    resetLocal()
    notify('登录已过期，请重新登录')
    return
  }
  notify(error?.message || '操作失败，请稍后重试')
}

async function mutate(request, { success, refresh = true } = {}) {
  try {
    const state = await request()
    if (refresh && state) applyState(state)
    if (success) notify(success)
    return state
  } catch (error) {
    handleError(error)
    return null
  }
}

export async function syncState() {
  if (!terminal.loggedIn || terminal.syncing) return
  terminal.syncing = true
  try {
    applyState(await api.getState())
  } catch (error) {
    if (error?.status === 401) handleError(error)
  } finally {
    terminal.syncing = false
  }
}

export async function restoreSession() {
  try {
    if (!api.getToken()) return
    const state = await api.getState()
    applyState(state)
    terminal.loggedIn = true
  } catch (error) {
    if (error?.status === 401) api.setToken(null)
  } finally {
    terminal.booting = false
  }
}

/* ---------------- 提示 ---------------- */
let toastTimer = null
export function notify(message) {
  terminal.toast.message = message
  terminal.toast.visible = true
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    terminal.toast.visible = false
  }, 2400)
}

/* ---------------- 面板折叠 ---------------- */
export function togglePanel(id) {
  terminal.panels[id] = !terminal.panels[id]
}

/* ---------------- 台账 ---------------- */
export function recordStatusTone(status) {
  if (['等待接听', '连接中'].includes(status)) return 'amber'
  if (['正常挂断', '已连接', '已发送', '已接收', '通话中'].includes(status)) return 'success'
  return 'blue'
}

export function recordKindClass(type) {
  return type === '电话' ? 'is-phone' : type === '短信' ? 'is-sms' : 'is-data'
}

/* ---------------- 通话 ---------------- */
export function setNumber(value) {
  terminal.number = String(value).slice(0, 15)
}

export function pressKey(key) {
  if (key === '清空') return setNumber('')
  if (key === '⌫') return setNumber(terminal.number.slice(0, -1))
  setNumber(terminal.number + key)
}

export async function dial() {
  const number = terminal.number.trim()
  if (!number || terminal.state !== 'idle') return
  terminal.callRejectReason = ''
  terminal.audioArmed = true
  playAudio()
  const state = await mutate(() => api.dial(number))
  if (!state) stopAudio()
}

export async function answerCall() {
  if (terminal.state !== 'incoming') return
  terminal.audioArmed = true
  playAudio()
  const state = await mutate(() => api.answerCall())
  if (!state) stopAudio()
}

export async function rejectCall() {
  if (terminal.state !== 'incoming') return
  await mutate(() => api.rejectCall())
}

export async function hangup() {
  if (!['active', 'dialing'].includes(terminal.state)) return
  await mutate(() => api.hangupCall())
}

export function dismissCallReject() {
  terminal.callRejectReason = ''
}

export function pickAudioFile(file) {
  if (!file) return
  if (audioUrl) URL.revokeObjectURL(audioUrl)
  audioUrl = URL.createObjectURL(file)
  terminal.audioName = file.name
  terminal.audioSource = audioUrl
  notify('已载入本地话音')
}

/* ---------------- 注册 ---------------- */
/** 当前波束文案：与地图胶囊保持同一口径（beamType 1 = 区域波束，2 = 窄点波束） */
export function beamSelectionLabel(selection = terminal.mapSelection) {
  if (!selection?.spotBeamId) return '未选波束'
  const type = selection.beamType === 1 ? '区域波束' : '窄点波束'
  return `${type} #${selection.spotBeamId}`
}

export async function submitRegistration() {
  if (!['idle', 'failed'].includes(terminal.registration)) return
  const failNext = terminal.failNext
  terminal.failNext = false
  await mutate(() => api.register(failNext))
}

export function registrationFacts() {
  const ok = terminal.registration === 'ready'
  const busy = terminal.registration === 'pending'
  const failed = terminal.registration === 'failed'
  return {
    left: [
      ['当前卫星', terminal.mapSelection.satelliteName || '—'],
      ['当前波束', beamSelectionLabel()],
      ['网络', reported('network')],
      ['终端状态', ok ? '已注册' : busy ? '注册中' : failed ? '注册失败' : '待注册'],
      ['信号强度', `${signalPercent.value}%`]
    ],
    right: [
      ['通信服务商', reported('provider')],
      ['本地 IP', reported('ip')],
      ['经纬度', reported('position')],
      ['GPS 时间', reported('gpsTime')],
      ['软件版本', '3.6.3.3']
    ]
  }
}

/* ---------------- 数据连接 ---------------- */
export async function toggleRate(rate) {
  const connected = terminal.connectedRates.includes(rate)
  await mutate(() => (connected ? api.disconnectRate(rate) : api.connectRate(rate)))
}

/* ---------------- 短信 ---------------- */
export function setSmsFolder(folder) {
  terminal.folder = folder
  terminal.selectedSmsId = null
}

export async function markAllRead() {
  await mutate(() => api.readAllSms(), { success: '已将收件箱全部标为已读' })
}

export async function openSmsDetail(id) {
  const message = terminal.sms.find((m) => m.id === id)
  if (!message) return
  terminal.selectedSmsId = id
  terminal.dialog.type = 'sms-detail'
  terminal.dialog.smsId = id
  if (!message.read) {
    message.read = true
    try {
      applyState(await api.markSmsRead(id))
    } catch (error) {
      handleError(error)
    }
  }
}

export function openCompose(title, peer, body) {
  if (arguments.length === 0 && terminal.draft) {
    terminal.dialog.type = 'sms-compose'
    return
  }
  terminal.draft = { title: title || '新建短信', peer: peer || '', body: body || '' }
  terminal.dialog.type = 'sms-compose'
}

export function cancelCompose() {
  terminal.draft = null
  closeDialog()
}

export async function sendSms(peer, body) {
  const trimmedPeer = peer.trim()
  const trimmedBody = body.trim()
  if (!trimmedPeer || !trimmedBody || trimmedBody.length > 70) return false
  const state = await mutate(() => api.sendSms(trimmedPeer, trimmedBody))
  if (!state) return false
  const created = terminal.sms
    .filter((m) => m.box === 'out' && m.peer === trimmedPeer && m.body === trimmedBody)
    .sort((a, b) => b.id - a.id)[0]
  terminal.folder = 'out'
  terminal.selectedSmsId = created?.id ?? null
  terminal.draft = null
  closeDialog()
  notify('短信已发送')
  return true
}

export async function markSmsUnread(id) {
  const state = await mutate(() => api.markSmsUnread(id))
  if (state) {
    terminal.selectedSmsId = null
    closeDialog()
  }
}

export async function toggleSmsStar(id) {
  await mutate(() => api.toggleSmsStar(id))
}

export function requestDeleteSms(id) {
  terminal.dialog.type = 'sms-delete'
  terminal.dialog.smsId = id
}

export async function deleteSms(id) {
  const state = await mutate(() => api.deleteSms(id))
  if (state) {
    terminal.selectedSmsId = null
    closeDialog()
    notify('短信已删除')
  }
}

/* ---------------- 弹窗 ---------------- */
export function openRecord(id) {
  terminal.dialog.type = 'record'
  terminal.dialog.recordId = id
}

export function openSettings(tab = 'sim') {
  terminal.dialog.type = 'settings'
  terminal.dialog.settingsTab = tab
}

export function openSpectrum() {
  terminal.dialog.type = 'spectrum'
}

export function openAlarms() {
  terminal.dialog.type = 'alarms'
}

/** 清空告警日志（接口返回 204，需要再同步一次状态以刷新角标） */
export async function clearAlarms() {
  try {
    await api.clearAlarms()
    notify('已清空告警记录')
    await syncState()
  } catch (error) {
    handleError(error)
  }
}

export function closeDialog() {
  terminal.dialog.type = null
  terminal.dialog.recordId = null
  terminal.dialog.smsId = null
}

export async function saveSettings(payload) {
  const state = await mutate(() => api.saveSettings(payload))
  if (state) {
    closeDialog()
    notify('已保存演示配置')
  }
}

export function recordDetailFields(record) {
  if (!record) return []
  const live = record.id === terminal.sessionId && terminal.state === 'active'
  const fields = [
    ['事件时间', `${record.time}（北京时间）`],
    ['事件类型', record.type],
    ['事件', record.event],
    ['方向', record.direction],
    ['状态', record.status]
  ]
  if (record.type === '电话') fields.push(['通话时长', live ? elapsed.value : record.duration || '未接通'])
  if (record.type === '数据') fields.push(['业务', 'Streaming'], ['速率', record.peer])
  if (record.type === '短信') fields.push(['短信正文', recordSummary(record)])
  return fields
}

export function redial(peer) {
  closeDialog()
  terminal.panels.phone = true
  setNumber(peer)
  notify(`已填入终端 ${peer}`)
}

/* ---------------- 登录 / 时钟 ---------------- */
/**
 * 登录。返回 true 表示成功。
 * options.silent 为 true 时不在界面弹提示，由登录页自行展示错误；
 * options.holdMs 用于成功后保留登录页的成功态（"链路已建立"）再切换工作台。
 */
export async function login(account, password = 'demo1234', options = {}) {
  terminal.loggingIn = true
  terminal.loginPhase = 'verifying'
  terminal.loginError = ''
  try {
    const data = await api.login(account, password)
    api.setToken(data.token)
    if (options.holdMs) {
      terminal.loginPhase = 'success'
      await new Promise((resolve) => setTimeout(resolve, options.holdMs))
    }
    applyState(data.state)
    terminal.loggedIn = true
    terminal.loginPhase = 'idle'
    terminal.panels = { reg: true, phone: false, sms: false, data: false }
    closeDialog()
    return true
  } catch (error) {
    terminal.loginError = error?.message || '账号或密码不正确'
    terminal.loginPhase = 'idle'
    if (!options.silent) handleError(error)
    return false
  } finally {
    terminal.loggingIn = false
  }
}

export async function logout() {
  try {
    if (api.getToken()) await api.logout()
  } catch (error) {
    if (error?.status !== 401) handleError(error)
  } finally {
    api.setToken(null)
    resetLocal()
  }
}

export function tick() {
  terminal.nowTs = Date.now()
  const parts = timeString().split(' ')
  terminal.clock = `北京时间 ${parts[1] || ''}`
}
