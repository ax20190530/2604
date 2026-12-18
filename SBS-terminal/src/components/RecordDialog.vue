<script setup>
import { computed } from 'vue'
import AppDialog from './AppDialog.vue'
import {
  terminal,
  currentRecord,
  closeDialog,
  peerLabel,
  recordDetailFields,
  recordStatusTone,
  redial
} from '../stores/terminal'

const open = computed({
  get: () => terminal.dialog.type === 'record',
  set: (value) => {
    if (!value) closeDialog()
  }
})

const record = currentRecord
const fields = computed(() => recordDetailFields(record.value))
</script>

<template>
  <AppDialog v-model="open" :title="record ? `${record.type}详情` : '通信详情'" :width="520">
    <template v-if="record">
      <div class="dialog-headline">
        <h3>{{ peerLabel(record.peer) }}</h3>
        <span class="pill" :class="`pill--${recordStatusTone(record.status)}`">{{ record.status }}</span>
      </div>
      <dl class="detail-grid">
        <div v-for="[label, value] in fields" :key="label">
          <dt>{{ label }}</dt>
          <dd>{{ value }}</dd>
        </div>
      </dl>
      <div class="dialog-actions">
        <button class="btn" type="button" @click="closeDialog">关闭</button>
        <button
          v-if="record.type === '电话'"
          class="btn btn--primary"
          type="button"
          :disabled="terminal.state !== 'idle'"
          @click="redial(record.peer)"
        >
          回拨填号
        </button>
      </div>
    </template>
  </AppDialog>
</template>
