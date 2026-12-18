<script setup>
import { computed } from 'vue'
import AppDialog from './AppDialog.vue'
import { terminal, sendSms, cancelCompose } from '../stores/terminal'

const open = computed({
  get: () => terminal.dialog.type === 'sms-compose',
  set: (value) => {
    if (!value) terminal.dialog.type = null
  }
})

const title = computed(() => terminal.draft?.title || '新建短信')

const peer = computed({
  get: () => terminal.draft?.peer ?? '',
  set: (value) => {
    if (terminal.draft) terminal.draft.peer = value
  }
})

const body = computed({
  get: () => terminal.draft?.body ?? '',
  set: (value) => {
    if (terminal.draft) terminal.draft.body = value.slice(0, 70)
  }
})

const valid = computed(() => Boolean(peer.value.trim() && body.value.trim()))

function send() {
  if (!valid.value) return
  sendSms(peer.value, body.value)
}
</script>

<template>
  <AppDialog v-model="open" :title="title" :width="480">
    <form class="compose-form" @submit.prevent="send">
      <label class="field-block">
        <span class="field-label">接收终端号</span>
        <el-input v-model="peer" inputmode="tel" placeholder="输入终端号" />
      </label>
      <label class="field-block">
        <span class="field-label">短信正文</span>
        <el-input
          v-model="body"
          type="textarea"
          :rows="4"
          maxlength="70"
          resize="none"
          placeholder="最多 70 字"
          aria-describedby="sms-count"
        />
      </label>
      <div class="compose-meta">
        <span id="sms-count" class="compose-count">{{ body.length }} / 70 字</span>
        <div class="dialog-actions" style="margin-top: 0">
          <button class="btn" type="button" @click="cancelCompose">取消</button>
          <button class="btn btn--primary" type="submit" :disabled="!valid">发送短信</button>
        </div>
      </div>
    </form>
  </AppDialog>
</template>
