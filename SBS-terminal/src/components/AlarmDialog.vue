<script setup>
import { computed } from 'vue'
import AppDialog from './AppDialog.vue'
import { terminal, closeDialog, clearAlarms } from '../stores/terminal'
import { voiceStates } from '../stores/terminal'

const open = computed({
  get: () => terminal.dialog.type === 'alarms',
  set: (value) => {
    if (!value) closeDialog()
  }
})

const overview = computed(() => [
  ['工作状态', voiceStates[terminal.state] || '—', terminal.state === 'idle' ? 'ok' : 'warn'],
  ['电台 IP', terminal.report?.ip || '—', ''],
  ['当前 GPS', terminal.report?.position || '—', ''],
  ['信号电平', terminal.report?.level || '—', ''],
  ['信噪比', terminal.report?.snr || '—', '']
])

const alarms = computed(() => terminal.alarms || [])

/* 弹层只展示时分秒，日期由列表顺序体现 */
function shortTime(time) {
  const text = String(time || '')
  const clock = text.split(' ')[1]
  return clock || text
}

const levelText = { error: 'ERR', warn: 'WRN', info: 'INF' }
</script>

<template>
  <AppDialog v-model="open" title="系统状态与告警" width="min(760px, 94vw)">
    <dl class="alarm-overview">
      <div v-for="[label, value, tone] in overview" :key="label" class="alarm-cell">
        <dt>{{ label }}</dt>
        <dd :class="tone ? `is-${tone}` : ''">{{ value }}</dd>
      </div>
    </dl>

    <p class="alarm-section-title">异常告警记录</p>

    <div class="alarm-table-wrap">
      <table class="alarm-table">
        <thead>
          <tr>
            <th class="col-time">发生时间</th>
            <th class="col-code">错误码</th>
            <th>错误描述</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in alarms" :key="item.id">
            <td class="col-time">{{ shortTime(item.time) }}</td>
            <td class="col-code">
              <span class="alarm-code" :class="`is-${item.level}`">{{ item.code }}</span>
            </td>
            <td class="alarm-message">{{ item.message }}</td>
          </tr>
          <tr v-if="!alarms.length">
            <td colspan="3" class="alarm-empty">暂无告警记录</td>
          </tr>
        </tbody>
      </table>
    </div>

    <footer class="alarm-actions">
      <button class="btn btn--sm btn--ghost alarm-clear" type="button" :disabled="!alarms.length" @click="clearAlarms">
        清空日志
      </button>
      <button class="btn btn--sm btn--primary" type="button" @click="open = false">关闭</button>
    </footer>
  </AppDialog>
</template>

<style scoped>
.alarm-overview {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 8px 18px;
  margin: 0 0 14px;
  padding: 12px 14px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
  background: var(--panel-bg);
}

.alarm-cell {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  min-width: 0;
}

.alarm-cell dt {
  flex: none;
  font-size: 11px;
  color: var(--text-muted);
}

.alarm-cell dd {
  margin: 0;
  font-family: var(--font-mono);
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-main);
  text-align: right;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.alarm-cell dd.is-ok {
  color: var(--status-success);
}

.alarm-cell dd.is-warn {
  color: var(--status-warning);
}

.alarm-section-title {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 8px;
  font-size: 12px;
  font-weight: 700;
  color: var(--text-main);
}

.alarm-section-title::before,
.alarm-section-title::after {
  content: "";
  flex: 1;
  height: 1px;
  background: var(--border-soft);
}

.alarm-section-title::after {
  flex: 4;
}

.alarm-table-wrap {
  max-height: 260px;
  overflow-y: auto;
  border: 1px solid var(--border-color);
  border-radius: var(--radius);
}

.alarm-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 11.5px;
}

.alarm-table th {
  position: sticky;
  top: 0;
  padding: 7px 10px;
  background: var(--panel-header-bg);
  color: var(--panel-header-text);
  font-weight: 600;
  text-align: left;
  white-space: nowrap;
}

.alarm-table td {
  padding: 7px 10px;
  border-top: 1px solid var(--border-soft);
  color: var(--text-sub);
  vertical-align: middle;
}

.alarm-table tbody tr:hover {
  background: var(--brand-soft);
}

.col-time {
  width: 96px;
  font-family: var(--font-mono);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.col-code {
  width: 120px;
  white-space: nowrap;
}

.alarm-code {
  display: inline-block;
  padding: 0 6px;
  border: 1px solid currentColor;
  border-radius: 2px;
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.04em;
}

.alarm-code.is-error {
  color: var(--status-danger);
}

.alarm-code.is-warn {
  color: var(--status-warning);
}

.alarm-code.is-info {
  color: var(--brand-color);
}

.alarm-message {
  line-height: 1.5;
}

.alarm-empty {
  padding: 22px 10px;
  text-align: center;
  color: var(--text-muted);
}

.alarm-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}

.alarm-clear {
  color: var(--status-danger);
  border-color: var(--status-danger);
}
</style>
