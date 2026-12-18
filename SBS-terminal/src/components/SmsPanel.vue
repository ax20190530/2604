<script setup>
import { computed } from 'vue'
import {
  terminal,
  folders,
  folderMessages,
  unreadCount,
  togglePanel,
  setSmsFolder,
  markAllRead,
  openSmsDetail,
  openCompose
} from '../stores/terminal'

const badgeTone = computed(() => (unreadCount.value > 0 ? 'amber' : 'blue'))
const folderEntries = computed(() => Object.entries(folders))

const pad = (value) => String(value).padStart(2, '0')

/* 今天的消息只显示时分，历史消息显示月-日 */
function formatSmsTime(time) {
  const text = String(time || '')
  const [date, clock = ''] = text.split(' ')
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  if (date === today) return clock.slice(0, 5)
  return date.slice(5) || text
}

const isUnread = (message) => message.box === 'in' && !message.read

function flagText(message) {
  if (message.box === 'out') return '已发送'
  return message.read ? '已读' : '未读'
}

function startCompose() {
  openCompose()
}
</script>

<template>
  <section class="panel module">
    <h2>
      <button
        class="module-toggle"
        type="button"
        aria-controls="panel-sms"
        :aria-expanded="terminal.panels.sms"
        @click="togglePanel('sms')"
      >
        <span class="module-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M4 5h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H9l-5 4V6a1 1 0 0 1 1-1Z" />
            <path d="M8 10h8M8 13h5" />
          </svg>
        </span>
        <span class="module-name">短信</span>
        <span class="module-meta">
          <span class="pill" :class="`pill--${badgeTone}`" aria-live="polite">{{ unreadCount }} 条未读</span>
          <span class="module-arrow" aria-hidden="true">▾</span>
        </span>
      </button>
    </h2>

    <div v-show="terminal.panels.sms" id="panel-sms" class="module-body">
      <div class="sms-layout">
        <div class="sms-headbar">
          <div class="sms-folders" role="group" aria-label="短信文件夹">
            <button
              v-for="[key, label] in folderEntries"
              :key="key"
              class="filter-btn"
              type="button"
              :aria-pressed="terminal.folder === key"
              @click="setSmsFolder(key)"
            >
              {{ label }}
            </button>
          </div>
          <div class="sms-head-actions">
            <button
              v-if="terminal.folder === 'in'"
              class="sms-link"
              type="button"
              :disabled="!unreadCount"
              @click="markAllRead"
            >
              全部已读
            </button>
            <button class="btn btn--sm btn--primary" type="button" @click="startCompose">
              {{ terminal.draft ? '继续编辑' : '新建短信' }}
            </button>
          </div>
        </div>

        <div class="sms-scroll">
          <button
            v-for="message in folderMessages"
            :key="message.id"
            class="sms-item"
            :class="{ 'is-unread': isUnread(message), 'is-selected': terminal.selectedSmsId === message.id }"
            type="button"
            :aria-pressed="terminal.selectedSmsId === message.id"
            @click="openSmsDetail(message.id)"
          >
            <span class="sms-state" aria-hidden="true">
              <span v-if="message.star" class="sms-star">★</span>
              <span v-else class="sms-dot"></span>
            </span>
            <span class="sms-body">
              <span class="sms-row">
                <b class="sms-peer">{{ message.peer }}</b>
                <span class="sms-time">{{ formatSmsTime(message.time) }}</span>
              </span>
              <span class="sms-row">
                <span class="sms-preview">{{ message.body }}</span>
                <span class="sms-flag">{{ flagText(message) }}</span>
              </span>
            </span>
          </button>
          <p v-if="!folderMessages.length" class="sms-empty">暂无短信</p>
        </div>
      </div>
    </div>
  </section>
</template>
