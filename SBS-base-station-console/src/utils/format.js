export function formatTime(value) {
  if (!value) return '—'
  if (typeof value === 'number') {
    const d = new Date(value)
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
  }
  return String(value).replace('T', ' ').slice(0, 19)
}

export function formatDuration(seconds) {
  if (seconds === null || seconds === undefined) return '—'
  const s = Number(seconds)
  if (Number.isNaN(s)) return '—'
  if (s < 60) return `${s} 秒`
  const m = Math.floor(s / 60)
  const rest = s % 60
  return `${m} 分 ${rest} 秒`
}

export function formatBytes(bytes) {
  if (bytes === null || bytes === undefined) return '—'
  const value = Number(bytes)
  if (Number.isNaN(value)) return '—'
  if (value < 1024) return `${value} B`
  if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KB`
  return `${(value / 1024 / 1024).toFixed(2)} MB`
}

export const REG_STATUS = {
  SUCCESS: { label: '注册成功', type: 'success' },
  PENDING: { label: '待审批', type: 'warning' },
  FAILED: { label: '注册失败', type: 'danger' }
}

export const CALL_STATUS = {
  PENDING_APPROVAL: { label: '待审批', type: 'warning' },
  RINGING: { label: '振铃中', type: 'warning' },
  ACTIVE: { label: '通话中', type: 'success' },
  ENDED: { label: '已结束', type: 'info' },
  REJECTED: { label: '已拒接', type: 'danger' },
  FAILED: { label: '呼叫失败', type: 'danger' }
}

export const CALL_DIRECTION = {
  OUTBOUND: '终端呼出',
  INBOUND: '基站呼入终端'
}

export const SMS_DIRECTION = {
  MO: '终端上行',
  MT: '基站下行'
}

export const SMS_SOURCE = {
  TERMINAL: '终端发送',
  AUTO_REPLY: '对端自动回复',
  CONSOLE: '操作台下发',
  SIMULATION: '测试触发'
}

export const DATA_STATUS = {
  ACTIVE: { label: '连接中', type: 'success' },
  PENDING_APPROVAL: { label: '待审批', type: 'warning' },
  CLOSED: { label: '已断开', type: 'info' }
}

export const APPROVAL_BIZ_TYPE = {
  REGISTRATION: { label: '网络注册', type: 'primary' },
  CALL: { label: '语音通话', type: 'success' },
  SMS: { label: '短信发送', type: 'warning' },
  DATA: { label: '数据连接', type: 'info' }
}

export const APPROVAL_STATUS = {
  PENDING: { label: '待审批', type: 'warning' },
  APPROVED: { label: '已通过', type: 'success' },
  REJECTED: { label: '已拒绝', type: 'danger' },
  CANCELLED: { label: '已取消', type: 'info' }
}

export const BALANCE_LOG_TYPE = {
  INIT: { label: '初始额度', type: 'info' },
  RECHARGE: { label: '额度充值', type: 'success' },
  DEDUCT_CALL: { label: '通话扣费', type: 'warning' },
  DEDUCT_SMS: { label: '短信扣费', type: 'warning' },
  DEDUCT_DATA: { label: '数据扣费', type: 'warning' }
}

export const ALARM_STATUS = {
  OPEN: { label: '未确认', type: 'danger' },
  ACKED: { label: '已确认', type: 'warning' },
  CLEARED: { label: '已恢复', type: 'info' }
}

export const ALARM_SEVERITY = {
  critical: { label: '严重', type: 'danger' },
  warning: { label: '警告', type: 'warning' },
  info: { label: '提示', type: 'info' }
}

export const ALARM_TYPE = {
  REG_FAILED: '注册失败',
  TERMINAL_OFFLINE: '终端离线',
  CHANNEL_FULL: '信道占满'
}

export const CHANNEL_ACTIVITY = {
  IDLE: { label: '空闲', type: 'info' },
  VOICE: { label: '通话中', type: 'warning' },
  DATA: { label: '数据中', type: 'success' }
}

export const OPERATION_ACTION = {
  CONSOLE_DIAL: '呼叫终端',
  CONSOLE_HANGUP: '挂断通话',
  CONSOLE_SMS: '下发短信',
  FORCE_RELEASE: '强制释放',
  ALARM_ACK: '确认告警',
  RECHARGE: '终端充值',
  APPROVAL_APPROVE: '审批通过',
  APPROVAL_REJECT: '审批拒绝',
  APPROVAL_SETTING: '审批模式'
}

export const EVENT_TYPE = {
  'terminal.online': '终端上线',
  'terminal.offline': '终端离线',
  'registration.result': '注册受理',
  'registration.released': '释放资源',
  'location.updated': '位置更新',
  'call.updated': '通话变化',
  'sms.created': '短信收发',
  'data.updated': '数据连接',
  'alarm.created': '产生告警',
  'alarm.updated': '告警更新',
  'approval.created': '待审批业务',
  'approval.decided': '审批结果',
  'approval.setting': '审批模式',
  'balance.updated': '额度变动',
  'console.ready': '通道就绪'
}

export const TIMELINE_KIND = {
  REGISTRATION: { label: '注册', color: '#0d6f96' },
  CALL: { label: '通话', color: '#1f8a5b' },
  SMS: { label: '短信', color: '#7a5aa8' },
  DATA: { label: '数据', color: '#0f8a9c' },
  ALARM: { label: '告警', color: '#b7402f' },
  OPERATION: { label: '操作', color: '#a8681a' }
}

export const MAP_SATELLITES = {
  3: 'Middle-East (6-F1)',
  5: 'Asia-Pacific (4-F2)',
  6: 'Europe-Africa (4A-F4)',
  7: 'America (4-F3)'
}

export function mapSatelliteName(id) {
  if (id === null || id === undefined) return '—'
  return MAP_SATELLITES[id] || `卫星 #${id}`
}

function pad(value) {
  return value < 10 ? `0${value}` : `${value}`
}
