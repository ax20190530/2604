<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, getToken, getAccount, clearSession } from './api/client'
import {
  streamState,
  connectConsoleStream,
  closeConsoleStream
} from './composables/useConsoleStream'
import LoginView from './components/LoginView.vue'
import SituationPanel from './components/SituationPanel.vue'
import BusinessPanel from './components/BusinessPanel.vue'
import AlarmLogPanel from './components/AlarmLogPanel.vue'
import ApprovalCenterPanel from './components/ApprovalCenterPanel.vue'
import TerminalDetailDrawer from './components/TerminalDetailDrawer.vue'
import { useTheme } from './composables/useTheme'

const { isDark, toggleTheme } = useTheme()
const loggedIn = ref(!!getToken())
const account = ref(getAccount())
const activeTab = ref('situation')
const drawerAccount = ref('')
const openAlarms = ref(0)
const pendingApprovals = ref(0)
const callPrompt = ref(null)
const callPromptQueue = ref([])
const callActing = ref('')
const clock = ref('')
let clockTimer = null
let alarmTimer = null
let alarmDebounce = null
let callPromptTimer = null

const tabs = [
  { key: 'situation', label: '运行态势' },
  { key: 'business', label: '通信业务' },
  { key: 'approvals', label: '审批中心' },
  { key: 'alarms', label: '告警与日志' }
]

const docsUrl = 'http://127.0.0.1:3031/doc.html'
const debugUrl = 'http://127.0.0.1:3031/debug.html'

function tickClock() {
  const now = new Date()
  const pad = (value) => String(value).padStart(2, '0')
  clock.value = `${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`
}

async function refreshOpenAlarms() {
  if (!loggedIn.value || !getToken()) return
  try {
    const list = await api.alarms('OPEN')
    openAlarms.value = Array.isArray(list) ? list.length : 0
  } catch (e) {
    if (!getToken()) {
      loggedIn.value = false
    }
  }
}

async function refreshPendingApprovals() {
  if (!loggedIn.value || !getToken()) return
  try {
    const list = await api.approvals('PENDING')
    pendingApprovals.value = Array.isArray(list) ? list.length : 0
  } catch (e) {
    if (!getToken()) {
      loggedIn.value = false
    }
  }
}

function clearCallPromptTimer() {
  if (callPromptTimer) {
    clearTimeout(callPromptTimer)
    callPromptTimer = null
  }
}

// 来话确认弹窗展示 5 秒后自动前往审批中心
function startCallPromptTimer() {
  clearCallPromptTimer()
  callPromptTimer = setTimeout(() => {
    callPromptTimer = null
    if (!callPrompt.value) return
    openApprovalCenterFromPrompt()
  }, 5000)
}

function resetCallPrompts() {
  clearCallPromptTimer()
  callPrompt.value = null
  callPromptQueue.value = []
  callActing.value = ''
}

function onLogin(result) {
  loggedIn.value = true
  account.value = result.account
  activeTab.value = 'situation'
  drawerAccount.value = ''
  resetCallPrompts()
  connectConsoleStream()
  refreshOpenAlarms()
  refreshPendingApprovals()
}

function enqueueCallPrompt(event) {
  const data = event?.data || {}
  const approvalId = data.approvalId
  if (!approvalId) return
  if (String(callPrompt.value?.approvalId) === String(approvalId)) return
  if (callPromptQueue.value.some((item) => String(item.approvalId) === String(approvalId))) return
  const item = {
    approvalId,
    account: data.account || event.account || '—',
    target: data.target || '—',
    detail: event.detail || '',
    time: event.time || ''
  }
  if (callPrompt.value) {
    callPromptQueue.value.push(item)
    return
  }
  callPrompt.value = item
  startCallPromptTimer()
}

function showNextCallPrompt() {
  if (callPrompt.value || !callPromptQueue.value.length) return
  callPrompt.value = callPromptQueue.value.shift()
  startCallPromptTimer()
}

function closeCallPrompt() {
  clearCallPromptTimer()
  callPrompt.value = null
  callActing.value = ''
  showNextCallPrompt()
}

function openApprovalCenterFromPrompt() {
  clearCallPromptTimer()
  callPrompt.value = null
  callPromptQueue.value = []
  callActing.value = ''
  activeTab.value = 'approvals'
}

async function quickApproveCall() {
  const current = callPrompt.value
  if (!current) return
  callActing.value = 'approve'
  try {
    await api.approve(current.approvalId, '操作台快捷审批通过')
    ElMessage.success(`已通过终端 ${current.account} 的语音通话申请`)
    refreshPendingApprovals()
    refreshOpenAlarms()
    clearCallPromptTimer()
    callPrompt.value = null
    callActing.value = ''
    showNextCallPrompt()
  } catch (e) {
    ElMessage.error(e.message || '审批通过失败')
    callActing.value = ''
    refreshPendingApprovals()
    if (/已处理|不存在/.test(e.message || '')) {
      closeCallPrompt()
    }
  }
}

async function quickRejectCall() {
  const current = callPrompt.value
  if (!current) return
  callActing.value = 'reject'
  try {
    await api.reject(current.approvalId, '不符合基站授权条件')
    ElMessage.success(`已拒绝终端 ${current.account} 的语音通话申请`)
    refreshPendingApprovals()
    refreshOpenAlarms()
    clearCallPromptTimer()
    callPrompt.value = null
    callActing.value = ''
    showNextCallPrompt()
  } catch (e) {
    ElMessage.error(e.message || '审批拒绝失败')
    callActing.value = ''
    refreshPendingApprovals()
    if (/已处理|不存在/.test(e.message || '')) {
      closeCallPrompt()
    }
  }
}

function handleStreamEvent(event) {
  if (!event || !loggedIn.value) return
  if (
    event.type === 'approval.created' &&
    event.data?.bizType === 'CALL' &&
    event.data?.status === 'PENDING'
  ) {
    enqueueCallPrompt(event)
    return
  }
  if (
    event.type === 'approval.decided' &&
    callPrompt.value &&
    String(event.data?.approvalId) === String(callPrompt.value.approvalId)
  ) {
    closeCallPrompt()
  }
}

function openTerminal(accountName) {
  if (accountName) drawerAccount.value = accountName
}

async function logout() {
  try {
    await api.logout()
  } catch (e) {
    // 令牌可能已失效，忽略登出异常
  }
  closeConsoleStream()
  clearSession()
  loggedIn.value = false
  activeTab.value = 'situation'
  drawerAccount.value = ''
  openAlarms.value = 0
  pendingApprovals.value = 0
  resetCallPrompts()
}

function handleLogout() {
  ElMessageBox.confirm('确定退出基站操作台吗？', '退出确认', {
    confirmButtonText: '退出',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(() => logout()).catch(() => {})
}

watch(
  () => streamState.version,
  () => {
    if (alarmDebounce) clearTimeout(alarmDebounce)
    alarmDebounce = setTimeout(() => {
      alarmDebounce = null
      refreshOpenAlarms()
      refreshPendingApprovals()
    }, 400)
  }
)

watch(
  () => streamState.lastEvent,
  (event) => handleStreamEvent(event)
)

onMounted(() => {
  tickClock()
  clockTimer = setInterval(tickClock, 1000)
  if (loggedIn.value) {
    connectConsoleStream()
    refreshOpenAlarms()
    refreshPendingApprovals()
  }
  alarmTimer = setInterval(() => {
    refreshOpenAlarms()
    refreshPendingApprovals()
  }, 30000)
})

onBeforeUnmount(() => {
  if (clockTimer) clearInterval(clockTimer)
  if (alarmTimer) clearInterval(alarmTimer)
  if (alarmDebounce) clearTimeout(alarmDebounce)
  clearCallPromptTimer()
})
</script>

<template>
  <LoginView v-if="!loggedIn" @login="onLogin" />
  <div v-else class="page">
    <header class="topbar">
      <div class="brand">
        <strong>SBS 基站运行控制台</strong>
        <small>BASE STATION OPERATION CONSOLE</small>
      </div>
      <nav class="nav">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          :class="{ active: activeTab === tab.key }"
          @click="activeTab = tab.key"
        >{{ tab.label }}</button>
      </nav>
      <div class="top-right">
        <span class="stream-pill" :class="streamState.connected ? 'is-ok' : 'is-warn'">
          <i class="dot"></i>
          {{ streamState.connected ? '实时通道已连接' : streamState.reconnecting ? '实时通道重连中' : '实时通道未连接' }}
        </span>
        <span class="clock" title="当前时间">{{ clock }}</span>
        <button
          class="theme-btn"
          type="button"
          :title="isDark ? '切换为白昼模式' : '切换为战术暗色'"
          :aria-label="isDark ? '切换为白昼模式' : '切换为战术暗色'"
          @click="toggleTheme"
        >
          <svg v-if="!isDark" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
            <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5Z" />
          </svg>
          <svg v-else width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
            <circle cx="12" cy="12" r="4.5" />
            <path d="M12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M19.1 4.9l-1.8 1.8M6.7 17.3l-1.8 1.8" />
          </svg>
          <span>{{ isDark ? '白昼模式' : '战术暗色' }}</span>
        </button>
        <button class="alarm-bell" :class="{ has: pendingApprovals > 0 }" type="button" title="待审批业务" @click="activeTab = 'approvals'">
          待审批
          <span class="badge">{{ pendingApprovals }}</span>
        </button>
        <button class="alarm-bell" :class="{ has: openAlarms > 0 }" type="button" title="未确认告警" @click="activeTab = 'alarms'">
          告警
          <span class="badge">{{ openAlarms }}</span>
        </button>
        <details class="dev-menu">
          <summary>开发工具</summary>
          <div class="dev-pop">
            <a :href="docsUrl" target="_blank" rel="noopener">接口文档</a>
            <a :href="debugUrl" target="_blank" rel="noopener">在线调试</a>
          </div>
        </details>
        <span class="operator">操作员：{{ account }}</span>
        <el-button size="small" type="danger" plain @click="handleLogout">退出</el-button>
      </div>
    </header>
    <main class="content">
      <SituationPanel
        v-if="activeTab === 'situation'"
        @open-terminal="openTerminal"
        @goto-alarms="activeTab = 'alarms'"
      />
      <BusinessPanel v-else-if="activeTab === 'business'" />
      <ApprovalCenterPanel
        v-else-if="activeTab === 'approvals'"
        @changed="refreshOpenAlarms(); refreshPendingApprovals()"
      />
      <AlarmLogPanel v-else-if="activeTab === 'alarms'" />
    </main>
    <TerminalDetailDrawer v-model:account="drawerAccount" @changed="refreshOpenAlarms" />

    <el-dialog
      :model-value="!!callPrompt"
      title="终端语音通话确认"
      width="460px"
      align-center
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      @update:model-value="(visible) => { if (!visible) closeCallPrompt() }"
    >
      <template v-if="callPrompt">
        <div class="call-confirm-head">
          <span class="call-confirm-mark">!</span>
          <div class="call-confirm-main">
            <strong>终端 {{ callPrompt.account }} 发起语音通话</strong>
            <span>呼叫对端：{{ callPrompt.target }}</span>
          </div>
        </div>
        <div class="call-confirm-grid">
          <span>申请编号</span>
          <b>#{{ callPrompt.approvalId }}</b>
          <span>申请终端</span>
          <b>{{ callPrompt.account }}</b>
          <span>呼叫对端</span>
          <b>{{ callPrompt.target }}</b>
          <span>申请说明</span>
          <b>{{ callPrompt.detail }}</b>
        </div>
        <p class="call-confirm-tip">可在此快捷通过或拒绝；5 秒后自动前往审批中心。</p>
      </template>
      <template #footer>
        <div class="call-confirm-actions">
          <el-button
            type="danger"
            plain
            :loading="callActing === 'reject'"
            :disabled="callActing === 'approve'"
            @click="quickRejectCall"
          >
            拒绝
          </el-button>
          <el-button
            type="success"
            :loading="callActing === 'approve'"
            :disabled="callActing === 'reject'"
            @click="quickApproveCall"
          >
            通过
          </el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.call-confirm-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-left: 4px solid var(--status-warning);
  border-radius: 6px;
  background: var(--soft-warning);
}

.call-confirm-mark {
  flex: none;
  display: inline-grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--status-warning);
  color: var(--text-on-brand);
  font-weight: 700;
  font-size: 15px;
}

.call-confirm-main {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  color: var(--text);
  font-size: 13px;
}

.call-confirm-main strong {
  font-size: 14px;
  color: var(--status-warning);
}

.call-confirm-grid {
  display: grid;
  grid-template-columns: 76px minmax(0, 1fr);
  gap: 7px 10px;
  margin-top: 12px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--panel-soft);
  font-size: 12px;
}

.call-confirm-grid span {
  color: var(--muted);
}

.call-confirm-grid b {
  color: var(--text);
  font-weight: 600;
  word-break: break-word;
}

.call-confirm-tip {
  margin: 10px 0 0;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.6;
}

.call-confirm-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
