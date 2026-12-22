<script setup>
import { ref, computed, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import { useLiveRefresh } from '../composables/useLiveRefresh'
import { formatTime, formatDuration, CALL_STATUS, CALL_DIRECTION } from '../utils/format'

const props = defineProps({
  account: { type: String, default: '' },
  activeOnly: { type: Boolean, default: false }
})

const calls = ref([])
const error = ref('')
const page = ref(1)
const pageSize = ref(10)

const filteredCalls = computed(() =>
  calls.value.filter((row) => {
    if (props.account && row.account !== props.account) return false
    if (props.activeOnly && row.status !== 'ACTIVE' && row.status !== 'RINGING') return false
    return true
  })
)

const pagedCalls = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredCalls.value.slice(start, start + pageSize.value)
})

watch(
  [() => props.account, () => props.activeOnly],
  () => { page.value = 1 }
)

watch(
  [() => filteredCalls.value.length, pageSize],
  ([total, size]) => {
    const maxPage = Math.max(1, Math.ceil(total / size))
    if (page.value > maxPage) page.value = maxPage
  }
)

async function load(showError = true) {
  try {
    calls.value = await api.calls()
    error.value = ''
  } catch (e) {
    error.value = e.message || '加载通话记录失败'
    if (showError) ElMessage.error(error.value)
  }
}

function hangup(row) {
  ElMessageBox.confirm(`确定挂断会话 #${row.id}（终端 ${row.account} / 对端 ${row.peer}）吗？`, '挂断确认', {
    confirmButtonText: '挂断',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await api.hangup(row.id)
      ElMessage.success('已挂断并通知终端')
      await load(false)
    } catch (e) {
      ElMessage.error(e.message || '挂断失败')
    }
  }).catch(() => {})
}

useLiveRefresh(() => load(false))
</script>

<template>
  <div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon style="margin-bottom: 14px" />

    <div class="panel fill-panel">
      <div class="panel-title">
        <h3>通话会话台账</h3>
        <div style="display: flex; align-items: center; gap: 10px">
          <span class="sub">共 {{ calls.length }} 条，当前显示 {{ filteredCalls.length }} 条 · 实时更新</span>
          <el-button size="small" @click="load(true)">刷新</el-button>
        </div>
      </div>

      <el-table :data="pagedCalls" size="small" height="calc(100vh - 362px)" border empty-text="暂无通话会话">
        <el-table-column prop="id" label="会话 ID" width="84" />
        <el-table-column label="发起时间" width="170">
          <template #default="{ row }">{{ formatTime(row.startedAt) }}</template>
        </el-table-column>
        <el-table-column prop="account" label="终端账号" width="130" />
        <el-table-column label="方向" width="120">
          <template #default="{ row }">{{ CALL_DIRECTION[row.direction] || row.direction }}</template>
        </el-table-column>
        <el-table-column prop="peer" label="对端号码" width="96" />
        <el-table-column label="状态" width="104">
          <template #default="{ row }">
            <el-tag :type="(CALL_STATUS[row.status] || {}).type || 'info'" size="small">
              {{ (CALL_STATUS[row.status] || {}).label || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="接听时间" width="170">
          <template #default="{ row }">{{ formatTime(row.answeredAt) }}</template>
        </el-table-column>
        <el-table-column label="时长" width="100">
          <template #default="{ row }">{{ formatDuration(row.durationSeconds) }}</template>
        </el-table-column>
        <el-table-column label="结束原因" min-width="140">
          <template #default="{ row }">{{ row.endReason || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'ACTIVE' || row.status === 'RINGING'"
              size="small"
              type="danger"
              plain
              @click="hangup(row)"
            >挂断</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :total="filteredCalls.length"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          size="small"
          background
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.fill-panel {
  margin-bottom: 0;
}

.table-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}
</style>
