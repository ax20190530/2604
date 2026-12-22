<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useLiveRefresh } from '../composables/useLiveRefresh'
import { APPROVAL_BIZ_TYPE, APPROVAL_STATUS, formatTime } from '../utils/format'

const emit = defineEmits(['changed'])

const approvals = ref([])
const settings = ref([])
const statusFilter = ref('PENDING')
const bizFilter = ref('')
const loading = ref(false)
const acting = ref('')
const error = ref('')
const rejectDialogVisible = ref(false)
const rejectingRow = ref(null)
const rejectReason = ref('')
const page = ref(1)
const pageSize = ref(10)

const REJECT_REASONS = [
  '不符合基站授权条件',
  '终端当前状态不允许该业务',
  '目标终端不可达或占线',
  '业务参数不符合规范',
  '当前时段限制该业务'
]

const bizOptions = [
  { value: 'REGISTRATION', label: '网络注册' },
  { value: 'CALL', label: '语音通话' },
  { value: 'SMS', label: '短信发送' },
  { value: 'DATA', label: '数据连接' }
]

async function load(showError = false) {
  try {
    const [list, settingList] = await Promise.all([
      api.approvals(statusFilter.value || undefined),
      api.approvalSettings()
    ])
    approvals.value = Array.isArray(list) ? list : []
    settings.value = Array.isArray(settingList) ? settingList : []
    error.value = ''
  } catch (e) {
    error.value = e.message || '加载审批中心失败'
    if (showError) ElMessage.error(error.value)
  }
}

useLiveRefresh(() => load(false), { debounce: 300 })

onMounted(() => load(true))

const filteredApprovals = computed(() => approvals.value.filter((item) => {
  if (bizFilter.value && item.bizType !== bizFilter.value) return false
  if (statusFilter.value && item.status !== statusFilter.value) return false
  return true
}))

const pagedApprovals = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredApprovals.value.slice(start, start + pageSize.value)
})

watch([statusFilter, bizFilter], () => { page.value = 1 })

watch(
  [() => filteredApprovals.value.length, pageSize],
  ([total, size]) => {
    const maxPage = Math.max(1, Math.ceil(total / size))
    if (page.value > maxPage) page.value = maxPage
  }
)

const pendingCount = computed(() => approvals.value.filter((item) => item.status === 'PENDING').length)

function settingOf(bizType) {
  return settings.value.find((item) => item.bizType === bizType) || { bizType, autoApprove: false }
}

async function toggleSetting(bizType, value) {
  acting.value = `setting-${bizType}`
  try {
    settings.value = await api.updateApprovalSetting(bizType, value)
    const label = (APPROVAL_BIZ_TYPE[bizType] || {}).label || bizType
    ElMessage.success(`${label}已切换为${value ? '自动通过' : '人工审批'}`)
    await load()
    emit('changed')
  } catch (e) {
    ElMessage.error(e.message || '设置审批模式失败')
    await load()
  } finally {
    acting.value = ''
  }
}

async function approve(row) {
  acting.value = `approve-${row.id}`
  try {
    await api.approve(row.id, '操作台审批通过')
    ElMessage.success(`已通过终端 ${row.account} 的${(APPROVAL_BIZ_TYPE[row.bizType] || {}).label || row.title}申请`)
    await load()
    emit('changed')
  } catch (e) {
    ElMessage.error(e.message || '审批通过失败')
    await load()
  } finally {
    acting.value = ''
  }
}

function reject(row) {
  rejectingRow.value = row
  rejectReason.value = REJECT_REASONS[0]
  rejectDialogVisible.value = true
}

async function submitReject() {
  const row = rejectingRow.value
  if (!row) return
  if (!rejectReason.value) {
    ElMessage.warning('请选择拒绝原因')
    return
  }
  acting.value = `reject-${row.id}`
  try {
    await api.reject(row.id, rejectReason.value)
    ElMessage.success(`已拒绝终端 ${row.account} 的申请`)
    rejectDialogVisible.value = false
    rejectingRow.value = null
    await load()
    emit('changed')
  } catch (e) {
    ElMessage.error(e.message || '审批拒绝失败')
    await load()
    if (/已处理|不存在/.test(e.message || '')) {
      rejectDialogVisible.value = false
      rejectingRow.value = null
    }
  } finally {
    acting.value = ''
  }
}

function statusType(status) {
  return (APPROVAL_STATUS[status] || {}).type || 'info'
}

function statusLabel(status) {
  return (APPROVAL_STATUS[status] || {}).label || status
}

function bizTypeLabel(bizType) {
  return (APPROVAL_BIZ_TYPE[bizType] || {}).label || bizType
}

function displayDetail(detail) {
  return (detail || '').replace(/（[^）]*(?:额度|余额|计费|免费)[^）]*）/g, '').trim()
}
</script>

<template>
  <div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon style="margin-bottom: 14px" />

    <section class="panel">
      <div class="panel-title">
        <h3>业务审批模式</h3>
        <span class="sub">默认人工审批：注册 / 通话 / 短信 / 数据申请均先进入待审批；开启自动通过后该类业务不再拦截</span>
      </div>
      <div class="setting-grid">
        <div
          v-for="biz in bizOptions"
          :key="biz.value"
          class="setting-card"
          :class="{ 'is-auto': settingOf(biz.value).autoApprove }"
        >
          <div class="setting-info">
            <div class="setting-name">
              <strong>{{ biz.label }}</strong>
              <span class="mode-pill" :class="{ 'is-auto': settingOf(biz.value).autoApprove }">
                {{ settingOf(biz.value).autoApprove ? '自动通过' : '人工审批' }}
              </span>
            </div>
            <span class="muted setting-desc">
              {{ settingOf(biz.value).autoApprove ? '该类申请直接通过并生效' : '该类申请先进入待审批队列' }}
            </span>
          </div>
          <el-switch
            :model-value="settingOf(biz.value).autoApprove"
            :loading="acting === `setting-${biz.value}`"
            @change="(value) => toggleSetting(biz.value, value)"
          />
        </div>
      </div>
    </section>

    <section class="panel fill-panel">
      <div class="panel-title">
        <h3>审批中心</h3>
        <div class="title-tools">
          <span class="sub">当前筛选共 {{ filteredApprovals.length }} 条<span v-if="statusFilter === 'PENDING'"> · 待审批 {{ pendingCount }} 条</span></span>
          <el-button size="small" @click="load(true)">刷新</el-button>
        </div>
      </div>
      <div class="toolbar">
        <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width: 150px" @change="load(false)">
          <el-option label="待审批" value="PENDING" />
          <el-option label="已通过" value="APPROVED" />
          <el-option label="已拒绝" value="REJECTED" />
          <el-option label="已取消" value="CANCELLED" />
        </el-select>
        <el-select v-model="bizFilter" placeholder="业务类型" clearable style="width: 150px">
          <el-option v-for="biz in bizOptions" :key="biz.value" :label="biz.label" :value="biz.value" />
        </el-select>
        <el-button size="small" text @click="statusFilter = ''; bizFilter = ''; load(false)">重置筛选</el-button>
      </div>
      <el-table v-loading="loading" :data="pagedApprovals" size="small" height="calc(100vh - 452px)" border empty-text="暂无审批申请">
        <el-table-column label="编号" width="72">
          <template #default="{ row }">#{{ row.id }}</template>
        </el-table-column>
        <el-table-column label="业务类型" width="110">
          <template #default="{ row }">
            <el-tag :type="(APPROVAL_BIZ_TYPE[row.bizType] || {}).type || 'info'" size="small">
              {{ bizTypeLabel(row.bizType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="account" label="申请终端" width="120" />
        <el-table-column label="目标" width="120">
          <template #default="{ row }">{{ row.target || '—' }}</template>
        </el-table-column>
        <el-table-column prop="title" label="申请标题" width="150" />
        <el-table-column label="申请说明" min-width="260" show-overflow-tooltip>
          <template #default="{ row }">{{ displayDetail(row.detail) }}</template>
        </el-table-column>
        <el-table-column label="申请时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="92">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="审批信息" min-width="170">
          <template #default="{ row }">
            <span v-if="row.decidedAt">{{ row.decidedBy || '—' }} · {{ formatTime(row.decidedAt) }}<template v-if="row.remark"> · {{ row.remark }}</template></span>
            <span v-else class="muted">等待操作员处理</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <el-button
                size="small"
                type="success"
                :loading="acting === `approve-${row.id}`"
                @click="approve(row)"
              >通过</el-button>
              <el-button
                size="small"
                type="danger"
                plain
                :loading="acting === `reject-${row.id}`"
                @click="reject(row)"
              >拒绝</el-button>
            </template>
            <span v-else class="muted">已处理</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="table-pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :total="filteredApprovals.length"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          size="small"
          background
        />
      </div>
    </section>

    <el-dialog
      v-model="rejectDialogVisible"
      title="拒绝审批"
      width="460px"
      align-center
      :close-on-click-modal="false"
    >
      <template v-if="rejectingRow">
        <div class="reject-target">
          <strong>终端 {{ rejectingRow.account }} 的「{{ rejectingRow.title }}」申请</strong>
          <span>请选择一个固定拒绝原因模板，原因将推送给终端并记录到审批结果。</span>
        </div>
        <div class="reject-reasons">
          <button
            v-for="reason in REJECT_REASONS"
            :key="reason"
            type="button"
            class="reason-option"
            :class="{ active: rejectReason === reason }"
            @click="rejectReason = reason"
          >
            <span class="reason-radio" aria-hidden="true"></span>
            <span>{{ reason }}</span>
          </button>
        </div>
      </template>
      <template #footer>
        <div class="reject-actions">
          <el-button @click="rejectDialogVisible = false">取消</el-button>
          <el-button
            type="danger"
            :loading="acting === `reject-${rejectingRow?.id}`"
            :disabled="!rejectReason"
            @click="submitReject"
          >确认拒绝</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.setting-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.setting-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-width: 0;
  padding: 12px 14px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--panel-soft);
  transition: border-color 0.2s, background 0.2s;
}

.setting-card.is-auto {
  border-color: var(--status-success);
  background: var(--soft-success);
}

.setting-info {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
  flex: 1;
}

.setting-name {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.setting-desc {
  font-size: 12px;
  line-height: 1.5;
}

.setting-card .el-switch {
  flex-shrink: 0;
}

.mode-pill {
  display: inline-flex;
  align-items: center;
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 11px;
  line-height: 18px;
  white-space: nowrap;
  color: var(--status-warning);
  background: var(--soft-warning);
  border: 1px solid var(--border);
}

.mode-pill.is-auto {
  color: var(--status-success);
  background: var(--soft-success);
  border-color: var(--status-success);
}

.panel-title .sub {
  line-height: 1.5;
  text-align: right;
}

.fill-panel {
  margin-bottom: 0;
}

.table-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}

.title-tools {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 10px;
}

.reject-target {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--panel-soft);
}

.reject-target strong {
  color: var(--text);
  font-size: 13px;
}

.reject-target span {
  color: var(--muted);
  font-size: 12px;
  line-height: 1.6;
}

.reject-reasons {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
}

.reason-option {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 9px 12px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--input-bg);
  color: var(--text);
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s, box-shadow 0.15s;
}

.reason-option:hover {
  border-color: var(--danger, #d64545);
}

.reason-option.active {
  border-color: var(--danger, #d64545);
  background: var(--soft-danger);
  box-shadow: inset 0 0 0 1px var(--danger, #d64545);
}

.reason-radio {
  flex: none;
  width: 14px;
  height: 14px;
  border: 1px solid var(--border);
  border-radius: 50%;
  background: var(--input-bg);
  box-sizing: border-box;
}

.reason-option.active .reason-radio {
  border: 4px solid var(--danger, #d64545);
}

.reject-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

@media (max-width: 1200px) {
  .setting-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .setting-grid {
    grid-template-columns: 1fr;
  }
}
</style>
