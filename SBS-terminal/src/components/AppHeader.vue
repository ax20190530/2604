<script setup>
import { computed } from 'vue'
import { ElMessageBox } from 'element-plus'
import { terminal, openSpectrum, openAlarms, openSettings, logout } from '../stores/terminal'
import { useTheme } from '../composables/useTheme'

const { isDark, toggleTheme } = useTheme()

const alarmCount = computed(() => terminal.alarms?.length || 0)
const alarmLabel = computed(() =>
  alarmCount.value ? `系统状态与告警，${alarmCount.value} 条未处理` : '系统状态与告警'
)

/* 退出登录需要二次确认，避免误触中断值守 */
async function handleLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录才能继续值守，确认退出？', '退出登录', {
      confirmButtonText: '退出登录',
      cancelButtonText: '取消',
      type: 'warning',
      closeOnClickModal: false
    })
  } catch (error) {
    return
  }
  await logout()
}
</script>

<template>
  <header class="topbar">
    <div class="brand">
      <span class="brand-logo" aria-hidden="true">⌁</span>
      <span class="brand-title">SBS 通信终端</span>
      <span class="brand-sub">SBS Communication Terminal</span>
    </div>
    <div class="top-actions">
      <button class="alarm-bell" type="button" :aria-label="alarmLabel" :title="alarmLabel" @click="openAlarms">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="M18 15.6V10a6 6 0 1 0-12 0v5.6L4.4 18h15.2L18 15.6Z" />
          <path d="M9.8 21h4.4" />
        </svg>
        <span v-if="alarmCount" class="alarm-badge" aria-hidden="true">{{ alarmCount > 99 ? '99+' : alarmCount }}</span>
      </button>

      <span class="top-divider" aria-hidden="true"></span>
      <button
        class="top-link"
        type="button"
        :title="isDark ? '切换为白昼模式' : '切换为战术暗色'"
        :aria-label="isDark ? '切换为白昼模式' : '切换为战术暗色'"
        @click="toggleTheme"
      >
        <svg v-if="!isDark" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
          <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5Z" />
        </svg>
        <svg v-else width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
          <circle cx="12" cy="12" r="4.5" />
          <path d="M12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M19.1 4.9l-1.8 1.8M6.7 17.3l-1.8 1.8" />
        </svg>
        <span>{{ isDark ? '白昼模式' : '战术暗色' }}</span>
      </button>

      <span class="top-divider" aria-hidden="true"></span>
      <button class="top-link" type="button" title="频谱图" aria-label="打开频谱图" @click="openSpectrum">
        <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
          <path d="M3.5 15v4M8 9v10M12.5 4.5v15M17 10v9M21.5 13.5v5.5" />
        </svg>
        <span>频谱图</span>
      </button>

      <span class="top-divider" aria-hidden="true"></span>
      <button class="top-link" type="button" title="系统配置" aria-label="打开系统配置" @click="openSettings()">
        <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
          <path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0" />
          <circle cx="16" cy="6" r="2" />
          <circle cx="10" cy="12" r="2" />
          <circle cx="18" cy="18" r="2" />
        </svg>
        <span>系统配置</span>
      </button>

      <template v-if="terminal.operator">
        <span class="top-divider" aria-hidden="true"></span>
        <span class="top-user" :title="`当前登录人：${terminal.operator}`">
          <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
            <circle cx="12" cy="8" r="3.6" />
            <path d="M4.5 20a7.5 7.5 0 0 1 15 0" />
          </svg>
          <span>{{ terminal.operator }}</span>
        </span>
      </template>

      <span class="top-divider" aria-hidden="true"></span>
      <button class="top-link top-link--logout" type="button" @click="handleLogout">退出登录</button>
    </div>
  </header>
</template>
