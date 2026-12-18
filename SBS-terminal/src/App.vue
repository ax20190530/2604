<script setup>
import { onBeforeUnmount, onMounted } from 'vue'
import LoginPage from './components/LoginPage.vue'
import AppHeader from './components/AppHeader.vue'
import StatusBar from './components/StatusBar.vue'
import MapPanel from './components/MapPanel.vue'
import CallRecords from './components/CallRecords.vue'
import NetworkRegistration from './components/NetworkRegistration.vue'
import PhonePanel from './components/PhonePanel.vue'
import SmsPanel from './components/SmsPanel.vue'
import DataPanel from './components/DataPanel.vue'
import DialogHost from './components/DialogHost.vue'
import ToastMessage from './components/ToastMessage.vue'
import { initTheme } from './composables/useTheme'
import { terminal, tick, syncState, restoreSession } from './stores/terminal'

initTheme()
tick()

let timer = null
onMounted(() => {
  restoreSession()
  timer = setInterval(() => {
    tick()
    if (terminal.loggedIn) syncState()
  }, 1000)
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<template>
  <!-- 启动 / 刷新：恢复本地会话期间显示 loading -->
  <div v-if="terminal.booting" class="boot-overlay" role="status" aria-live="polite">
    <div class="boot-ring" aria-hidden="true"></div>
    <p class="boot-title">SBS 通信终端</p>
    <p class="boot-desc">正在加载值守工作台…</p>
  </div>
  <template v-else>
    <LoginPage v-if="!terminal.loggedIn" />
    <div v-else class="app-shell">
      <AppHeader />
      <StatusBar />
      <main class="workbench">
        <div class="workbench-col workbench-left">
          <MapPanel />
          <CallRecords />
        </div>
        <div class="workbench-col workbench-right">
          <NetworkRegistration />
          <PhonePanel />
          <SmsPanel />
          <DataPanel />
        </div>
      </main>
      <DialogHost />
    </div>
  </template>
  <ToastMessage />
</template>

<style scoped>
.boot-overlay {
  position: fixed;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  background: var(--bg-color);
  z-index: 30;
}

.boot-ring {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  border: 2px solid var(--border-soft);
  border-top-color: var(--brand-color);
  animation: boot-spin 0.9s linear infinite;
}

.boot-title {
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.12em;
  color: var(--text-main);
}

.boot-desc {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.08em;
  color: var(--text-muted);
}

@keyframes boot-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
