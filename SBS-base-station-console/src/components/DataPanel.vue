<script setup>
import { ref, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useLiveRefresh } from '../composables/useLiveRefresh'
import { formatTime, formatDuration, formatBytes, DATA_STATUS } from '../utils/format'

const props = defineProps({
  account: { type: String, default: '' },
  activeOnly: { type: Boolean, default: false }
})

const sessions = ref([])
const error = ref('')
const page = ref(1)
const pageSize = ref(10)

const filteredSessions = computed(() =>
  sessions.value.filter((row) => {
    if (props.account && row.account !== props.account) return false
    if (props.activeOnly && row.status !== 'ACTIVE') return false
    return true
  })
)

const pagedSessions = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredSessions.value.slice(start, start + pageSize.value)
})

watch(
  [() => props.account, () => props.activeOnly],
  () => { page.value = 1 }
)

watch(
  [() => filteredSessions.value.length, pageSize],
  ([total, size]) => {
    const maxPage = Math.max(1, Math.ceil(total / size))
    if (page.value > maxPage) page.value = maxPage
  }
)

async function load(showError = true) {
  try {
    sessions.value = await api.dataSessions()
    error.value = ''
  } catch (e) {
    error.value = e.message || '加载数据连接台账失败'
    if (showError) ElMessage.error(error.value)
  }
}

useLiveRefresh(() => load(false))
</script>

<template>
  <div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon style="margin-bottom: 14px" />

    <div class="panel fill-panel">
      <div class="panel-title">
        <h3>数据连接会话台账</h3>
        <div style="display: flex; align-items: center; gap: 10px">
          <span class="sub">共 {{ sessions.length }} 条，当前显示 {{ filteredSessions.length }} 条 · 实时更新</span>
          <el-button size="small" @click="load(true)">刷新</el-button>
        </div>
      </div>
      <el-table :data="pagedSessions" size="small" height="calc(100vh - 362px)" border empty-text="暂无数据连接会话">
        <el-table-column prop="id" label="会话 ID" width="84" />
        <el-table-column prop="account" label="终端账号" width="130" />
        <el-table-column label="速率档位" width="110">
          <template #default="{ row }">{{ row.rateKbps }} kbps</template>
        </el-table-column>
        <el-table-column label="状态" width="104">
          <template #default="{ row }">
            <el-tag :type="(DATA_STATUS[row.status] || {}).type || 'info'" size="small">
              {{ (DATA_STATUS[row.status] || {}).label || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="建立时间" width="170">
          <template #default="{ row }">{{ formatTime(row.startedAt) }}</template>
        </el-table-column>
        <el-table-column label="断开时间" width="170">
          <template #default="{ row }">{{ formatTime(row.endedAt) }}</template>
        </el-table-column>
        <el-table-column label="时长" width="104">
          <template #default="{ row }">{{ formatDuration(row.durationSeconds) }}</template>
        </el-table-column>
        <el-table-column label="估算流量" min-width="110">
          <template #default="{ row }">{{ formatBytes(row.estimatedBytes) }}</template>
        </el-table-column>
      </el-table>

      <div class="table-pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :total="filteredSessions.length"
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
