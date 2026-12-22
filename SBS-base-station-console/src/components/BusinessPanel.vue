<script setup>
import { computed, ref } from 'vue'
import { api } from '../api/client'
import { useLiveRefresh } from '../composables/useLiveRefresh'
import { streamState } from '../composables/useConsoleStream'
import CallsPanel from './CallsPanel.vue'
import SmsPanel from './SmsPanel.vue'
import DataPanel from './DataPanel.vue'
import DownlinkDialog from './DownlinkDialog.vue'

const tab = ref('calls')
const terminals = ref([])
const filterAccount = ref('')
const activeOnly = ref(false)
const downlinkOpen = ref(false)

const defaultDownlinkAction = computed(() => (tab.value === 'sms' ? 'sms' : 'call'))

function openDownlink() {
  downlinkOpen.value = true
}

function handleDownlinkSuccess() {
  loadTerminals()
}

const tabs = [
  { key: 'calls', label: '通话监控' },
  { key: 'sms', label: '短信中心' },
  { key: 'data', label: '数据连接' }
]

async function loadTerminals() {
  try {
    terminals.value = await api.terminals()
  } catch (e) {
    // 终端筛选列表加载失败不阻塞业务面板展示
  }
}

useLiveRefresh(loadTerminals)
</script>

<template>
  <div>
    <section class="panel business-bar">
      <div class="business-tabs">
        <button
          v-for="item in tabs"
          :key="item.key"
          class="business-tab"
          :class="{ active: tab === item.key }"
          type="button"
          @click="tab = item.key"
        >{{ item.label }}</button>
      </div>
      <div class="toolbar business-toolbar">
        <span class="muted">终端筛选</span>
        <el-select v-model="filterAccount" clearable filterable placeholder="全部终端" style="width: 200px">
          <el-option
            v-for="item in terminals"
            :key="item.account"
            :label="`${item.account}${item.online ? '（在线）' : '（离线）'}`"
            :value="item.account"
          />
        </el-select>
        <el-checkbox v-if="tab !== 'sms'" v-model="activeOnly">仅看活跃</el-checkbox>
        <el-button type="primary" size="small" @click="openDownlink">定向下发</el-button>
        <span class="muted stream-tip">
          实时通道{{ streamState.connected ? '已连接' : streamState.reconnecting ? '重连中' : '未连接' }}，业务变化自动刷新
        </span>
      </div>
    </section>

    <CallsPanel v-if="tab === 'calls'" :account="filterAccount" :active-only="activeOnly" />
    <SmsPanel v-else-if="tab === 'sms'" :account="filterAccount" />
    <DataPanel v-else :account="filterAccount" :active-only="activeOnly" />

    <DownlinkDialog
      v-model="downlinkOpen"
      :default-account="filterAccount"
      :default-action="defaultDownlinkAction"
      @success="handleDownlinkSuccess"
    />
  </div>
</template>

<style scoped>
.business-bar {
  margin-bottom: 14px;
}

.business-tabs {
  display: flex;
  gap: 6px;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.business-tab {
  height: 30px;
  padding: 0 14px;
  border: 1px solid var(--border);
  border-radius: 4px;
  background: var(--panel-soft);
  color: var(--muted);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
}

.business-tab:hover {
  border-color: var(--brand);
  color: var(--brand-dark);
}

.business-tab.active {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-weight: 600;
}

.business-toolbar {
  margin-bottom: 0;
}

.stream-tip {
  margin-left: auto;
}
</style>
