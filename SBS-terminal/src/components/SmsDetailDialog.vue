<script setup>
import { computed } from 'vue'
import AppDialog from './AppDialog.vue'
import {
  terminal,
  currentSms,
  closeDialog,
  openCompose,
  markSmsUnread,
  toggleSmsStar,
  requestDeleteSms
} from '../stores/terminal'

const open = computed({
  get: () => terminal.dialog.type === 'sms-detail',
  set: (value) => {
    if (!value) closeDialog()
  }
})

const message = currentSms

const statusLabel = computed(() => {
  if (!message.value) return ''
  return message.value.box === 'out' ? '已发送' : message.value.read ? '已读' : '未读'
})

const statusTone = computed(() => {
  if (!message.value) return 'blue'
  return message.value.box === 'out' || message.value.read ? 'blue' : 'amber'
})

function reply() {
  openCompose('回复短信', message.value.peer)
}

function forward() {
  openCompose('转发短信', '', message.value.body)
}
</script>

<template>
  <AppDialog v-model="open" title="短信详情" :width="480">
    <template v-if="message">
      <div class="dialog-headline">
        <h3>{{ message.peer }}</h3>
        <span class="pill" :class="`pill--${statusTone}`">{{ statusLabel }}</span>
      </div>
      <div class="detail-meta">{{ message.time }} · {{ message.box === 'in' ? '接收' : '发送' }}</div>
      <p class="detail-text">{{ message.body }}</p>
      <div class="dialog-actions" style="justify-content: flex-start">
        <button v-if="message.box === 'in'" class="btn btn--sm" type="button" @click="reply">回复</button>
        <button v-if="message.box === 'in'" class="btn btn--sm" type="button" @click="markSmsUnread(message.id)">
          标为未读
        </button>
        <button class="btn btn--sm" type="button" @click="forward">转发</button>
        <button class="btn btn--sm" type="button" @click="toggleSmsStar(message.id)">
          {{ message.star ? '取消收藏' : '收藏' }}
        </button>
        <button class="btn btn--sm btn--danger" type="button" @click="requestDeleteSms(message.id)">删除</button>
        <button class="btn btn--sm" type="button" style="margin-left: auto" @click="closeDialog">关闭</button>
      </div>
    </template>
  </AppDialog>
</template>
