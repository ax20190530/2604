// 运行态势终端卡片与终端详情弹框共用的终端展示信息（IMEI/IMSI/IP/网络版本/信号强度等）

export function accountSeed(account) {
  let hash = 2166136261
  for (const ch of String(account || '')) {
    hash = Math.imul(hash ^ ch.charCodeAt(0), 16777619) >>> 0
  }
  return hash || 1
}

function digitSequence(seed, length) {
  let value = seed >>> 0
  let text = ''
  while (text.length < length) {
    value = (Math.imul(value, 1664525) + 1013904223) >>> 0
    text += String(value % 10)
  }
  return text.slice(0, length)
}

export function terminalIdentity(terminal) {
  if (terminal?.imei && terminal?.imsi) {
    return { imei: terminal.imei, imsi: terminal.imsi }
  }
  const seed = accountSeed(terminal?.account)
  return {
    imei: `86${digitSequence(seed, 13)}`,
    imsi: `46000${digitSequence(seed ^ 0x9e3779b9, 10)}`
  }
}

export function terminalIp(terminal) {
  if (terminal?.ip) return terminal.ip
  const seed = accountSeed(terminal?.account)
  return `10.${20 + (seed % 200)}.${((seed >>> 8) % 250) + 1}.${((seed >>> 16) % 250) + 1}`
}

export function terminalSignal(terminal) {
  if (!terminal?.registered) return '—'
  if (terminal.signalStrength !== undefined && terminal.signalStrength !== null) {
    return `${terminal.signalStrength} dBm`
  }
  const seed = accountSeed(terminal.account)
  return `${-(66 + (seed % 18))} dBm`
}

export function terminalNetworkVersion(terminal) {
  if (terminal?.networkVersion) return terminal.networkVersion
  const seed = accountSeed(terminal?.account)
  return `NR-V2.${1 + (seed % 4)}.${seed % 10}`
}

/** 取该终端最近一次成功注册的时间 */
export function latestRegistrationTime(registrations, account) {
  let latest = null
  for (const item of registrations || []) {
    if (!item || item.status !== 'SUCCESS' || item.account !== account) continue
    const time = item.requestTime || item.createdAt
    if (!time) continue
    if (!latest || new Date(time).getTime() > new Date(latest).getTime()) {
      latest = time
    }
  }
  return latest
}

export function resolveRegisteredAt(terminal, registrations) {
  if (!terminal?.registered) return null
  if (terminal.registeredAt) return terminal.registeredAt
  return latestRegistrationTime(registrations, terminal.account) || terminal.createdAt || null
}
