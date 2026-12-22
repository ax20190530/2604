<script setup>
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import { useLiveRefresh } from '../composables/useLiveRefresh'
import {
  ALARM_SEVERITY,
  ALARM_STATUS,
  ALARM_TYPE,
  EVENT_TYPE,
  OPERATION_ACTION,
  formatTime
} from '../utils/format'

const alarms = ref([])
const operationLogs = ref([])
const events = ref([])
const alarmFilter = ref('ALL')
const error = ref('')

const openCount = computed(() => alarms.value.filter((item) => item.status === 'OPEN').length)
const filteredAlarms = computed(() =>
  alarmFilter.value === 'ALL' ? alarms.value : alarms.value.filter((item) => item.status === alarmFilter.value)
)

async function loadAll() {
  try {
    const [alarmList, logList, eventList] = await Promise.all([
      api.alarms(),
      api.operationLogs(),
      api.recentEvents(30)
    ])
    alarms.value = alarmList
    operationLogs.value = (logList || []).filter(
      (item) => item.action !== 'RECHARGE' && !/额度|余额|计费|充值/.test(item.detail || '')
    )
    events.value = (eventList || [])
      .filter((item) => item.type !== 'balance.updated')
      .filter((item) => !/额度|余额|计费|充值/.test(`${item.title || ''}${item.detail || ''}`))
    error.value = ''
  } catch (e) {
    error.value = e.message || '告警与日志加载失败'
  }
}

useLiveRefresh(loadAll, { debounce: 300 })

function ack(row) {
  ElMessageBox.confirm(`确认告警 #${row.id}「${row.title}」（${row.account || '系统'}）吗？`, '确认告警', {
    confirmButtonText: '确认',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await api.ackAlarm(row.id)
      ElMessage.success(`告警 #${row.id} 已确认`)
      await loadAll()
    } catch (e) {
      ElMessage.error(e.message || '确认告警失败')
      await loadAll()
    }
  }).catch(() => {})
}

function ackAll() {
  if (!openCount.value) {
    ElMessage.info('当前没有未确认告警')
    return
  }
  ElMessageBox.confirm(`确认全部 ${openCount.value} 条未确认告警吗？`, '批量确认告警', {
    confirmButtonText: '全部确认',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      const acked = await api.ackAllAlarms()
      ElMessage.success(`已确认 ${acked.length} 条告警`)
      await loadAll()
    } catch (e) {
      ElMessage.error(e.message || '批量确认失败')
    }
  }).catch(() => {})
}
</script>

<template>
  <div class="alarm-panel">
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon class="alarm-error" />

    <section class="panel alarm-center">
      <div class="panel-title">
        <h3>告警中心</h3>
        <div class="title-tools">
          <span class="sub">
            共 {{ alarms.length }} 条 · 未确认 <strong :class="{ 'danger-text': openCount > 0 }">{{ openCount }}</strong> 条
          </span>
          <el-button size="small" @click="loadAll">刷新</el-button>
          <el-button size="small" type="primary" :disabled="!openCount" @click="ackAll">全部确认</el-button>
        </div>
      </div>
      <div class="toolbar">
        <button
          v-for="item in [
            { key: 'ALL', label: '全部' },
            { key: 'OPEN', label: '未确认' },
            { key: 'ACKED', label: '已确认' },
            { key: 'CLEARED', label: '已恢复' }
          ]"
          :key="item.key"
          class="filter-chip"
          :class="{ active: alarmFilter === item.key }"
          type="button"
          @click="alarmFilter = item.key"
        >{{ item.label }}</button>
      </div>
      <div class="alarm-table-wrap">
        <el-table :data="filteredAlarms" size="small" height="100%" border empty-text="当前筛选条件下暂无告警">
        <el-table-column prop="id" label="ID" width="64" />
        <el-table-column label="产生时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="级别" width="82">
          <template #default="{ row }">
            <el-tag :type="(ALARM_SEVERITY[row.severity] || {}).type || 'info'" size="small">
              {{ (ALARM_SEVERITY[row.severity] || {}).label || row.severity }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="96">
          <template #default="{ row }">{{ ALARM_TYPE[row.type] || row.type }}</template>
        </el-table-column>
        <el-table-column label="终端" width="112">
          <template #default="{ row }">{{ row.account || '系统' }}</template>
        </el-table-column>
        <el-table-column prop="title" label="标题" width="130" />
        <el-table-column prop="detail" label="详情" min-width="240" show-overflow-tooltip />
        <el-table-column label="状态" width="88">
          <template #default="{ row }">
            <el-tag :type="(ALARM_STATUS[row.status] || {}).type || 'info'" size="small">
              {{ (ALARM_STATUS[row.status] || {}).label || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="确认人 / 时间" width="172">
          <template #default="{ row }">
            <span v-if="row.ackedBy">{{ row.ackedBy }} · {{ formatTime(row.ackedAt) }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="82" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'OPEN'" size="small" type="primary" link @click="ack(row)">确认</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        </el-table>
      </div>
    </section>

    <section class="panel audit-panel">
      <div class="panel-title">
        <h3>操作审计</h3>
        <span class="sub">共 {{ operationLogs.length }} 条 · 记录呼叫、挂断、下发短信、强制释放与告警确认</span>
      </div>
      <div class="alarm-table-wrap">
        <el-table :data="operationLogs" size="small" height="100%" border empty-text="暂无操作审计记录">
        <el-table-column prop="id" label="ID" width="64" />
        <el-table-column label="操作时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="operator" label="操作员" width="110" />
        <el-table-column label="动作" width="110">
          <template #default="{ row }">{{ OPERATION_ACTION[row.action] || row.action }}</template>
        </el-table-column>
        <el-table-column prop="target" label="目标" width="120" />
        <el-table-column prop="detail" label="说明" min-width="260" show-overflow-tooltip />
        </el-table>
      </div>
    </section>

    <section class="panel event-panel">
      <div class="panel-title">
        <h3>事件流水</h3>
        <span class="sub">最近 {{ events.length }} 条（服务重启后清空，实时通道同步推送）</span>
      </div>
      <div class="alarm-table-wrap">
        <el-table :data="events" size="small" height="100%" border empty-text="暂无实时事件">
        <el-table-column label="时间" width="160">
          <template #default="{ row }">{{ formatTime(row.time) }}</template>
        </el-table-column>
        <el-table-column label="类型" width="104">
          <template #default="{ row }">{{ EVENT_TYPE[row.type] || row.type }}</template>
        </el-table-column>
        <el-table-column label="终端" width="112">
          <template #default="{ row }">{{ row.account || '系统' }}</template>
        </el-table-column>
        <el-table-column prop="title" label="标题" width="150" />
        <el-table-column prop="detail" label="详情" min-width="260" show-overflow-tooltip />
        </el-table>
      </div>
    </section>
  </div>
</template>

<style scoped>
.alarm-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: calc(100vh - 108px);
  min-height: 520px;
}

.alarm-error {
  flex: none;
  margin-bottom: 0;
}

.alarm-panel > .panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  margin-bottom: 0;
  overflow: hidden;
}

.alarm-center {
  flex: 1.15 1 0;
}

.audit-panel,
.event-panel {
  flex: 1 1 0;
}

.alarm-panel .panel-title {
  flex: none;
  margin-bottom: 10px;
}

.alarm-panel .toolbar {
  flex: none;
  margin-bottom: 8px;
}

.alarm-table-wrap {
  flex: 1 1 auto;
  min-height: 0;
}

.alarm-table-wrap :deep(.el-table) {
  height: 100%;
}

.title-tools {
  display: flex;
  align-items: center;
  gap: 10px;
}

.danger-text {
  color: var(--danger);
}

.filter-chip {
  height: 26px;
  padding: 0 12px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: var(--panel-soft);
  color: var(--muted);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.filter-chip:hover {
  border-color: var(--brand);
  color: var(--brand-dark);
}

.filter-chip.active {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-weight: 600;
}
</style>
