<script setup>
import { ref, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useLiveRefresh } from '../composables/useLiveRefresh'
import { formatTime, SMS_DIRECTION, SMS_SOURCE } from '../utils/format'

const props = defineProps({
  account: { type: String, default: '' }
})

const messages = ref([])
const error = ref('')
const page = ref(1)
const pageSize = ref(10)

const filteredMessages = computed(() =>
  messages.value.filter((row) => !props.account || row.account === props.account)
)

const pagedMessages = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredMessages.value.slice(start, start + pageSize.value)
})

watch(
  () => props.account,
  () => { page.value = 1 }
)

watch(
  [() => filteredMessages.value.length, pageSize],
  ([total, size]) => {
    const maxPage = Math.max(1, Math.ceil(total / size))
    if (page.value > maxPage) page.value = maxPage
  }
)

async function load(showError = true) {
  try {
    messages.value = await api.sms()
    error.value = ''
  } catch (e) {
    error.value = e.message || '加载短信记录失败'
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
        <h3>短信中心记录</h3>
        <div style="display: flex; align-items: center; gap: 10px">
          <span class="sub">共 {{ messages.length }} 条，当前显示 {{ filteredMessages.length }} 条（MO 终端上行 / MT 基站下行）· 实时更新</span>
          <el-button size="small" @click="load(true)">刷新</el-button>
        </div>
      </div>
      <el-table :data="pagedMessages" size="small" height="calc(100vh - 362px)" border empty-text="暂无短信记录">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="account" label="终端账号" width="130" />
        <el-table-column label="方向" width="100">
          <template #default="{ row }">
            <el-tag :type="row.direction === 'MO' ? 'primary' : 'success'" size="small">
              {{ SMS_DIRECTION[row.direction] || row.direction }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="peer" label="对端号码" width="96" />
        <el-table-column label="来源" width="130">
          <template #default="{ row }">{{ SMS_SOURCE[row.source] || row.source }}</template>
        </el-table-column>
        <el-table-column prop="body" label="短信正文" min-width="260" show-overflow-tooltip />
      </el-table>

      <div class="table-pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :total="filteredMessages.length"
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
