<script setup>
import { computed } from 'vue'
import AppDialog from './AppDialog.vue'
import { terminal, currentSms, closeDialog, deleteSms, openSmsDetail } from '../stores/terminal'

const open = computed({
  get: () => terminal.dialog.type === 'sms-delete',
  set: (value) => {
    if (!value) {
      if (terminal.dialog.smsId) openSmsDetail(terminal.dialog.smsId)
      else closeDialog()
    }
  }
})

const message = currentSms
</script>

<template>
  <AppDialog v-model="open" title="删除短信" :width="400">
    <template v-if="message">
      <p class="confirm-text">确定删除与终端 {{ message.peer }} 的这条短信？</p>
      <div class="dialog-actions">
        <button class="btn" type="button" @click="openSmsDetail(message.id)">取消</button>
        <button class="btn btn--danger is-solid" type="button" @click="deleteSms(message.id)">删除</button>
      </div>
    </template>
  </AppDialog>
</template>
