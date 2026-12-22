<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  defaultAccount: { type: String, default: '' },
  defaultAction: { type: String, default: 'call' },
  // 锁定下发对象（终端详情抽屉打开时固定为该终端，不可切换）
  lockAccount: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue', 'success'])

const ACTIONS = [
  { value: 'call', label: '语音呼叫', desc: '向目标终端发起模拟来电振铃' },
  { value: 'sms', label: '短信下发', desc: '向目标终端实时下发一条短信' },
  { value: 'release', label: '强制释放', desc: '释放注册资源并复位目标终端' }
]

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const terminals = ref([])
const loadingTerminals = ref(false)
const submitting = ref(false)
const form = reactive({
  account: '',
  action: 'call',
  peer: '9002',
  body: ''
})

const registeredTerminals = computed(() =>
  terminals.value.filter((item) => item.registered)
)

const locked = computed(() => props.lockAccount && !!props.defaultAccount)

const lockedTerminal = computed(() =>
  terminals.value.find((item) => item.account === props.defaultAccount) || null
)

const currentAction = computed(
  () => ACTIONS.find((item) => item.value === form.action) || ACTIONS[0]
)

const canSubmit = computed(() => {
  if (!form.account || loadingTerminals.value) return false
  if (form.action === 'call') {
    return !!form.peer.trim()
  }
  if (form.action === 'sms') {
    return !!form.peer.trim() && form.body.trim().length > 0 && form.body.trim().length <= 70
  }
  return true
})

const footerTip = computed(() => {
  if (!form.account) return '请先选择目标终端'
  return `目标终端：${form.account} · ${currentAction.value.label}`
})

async function loadTerminals() {
  loadingTerminals.value = true
  try {
    const list = await api.terminals()
    terminals.value = Array.isArray(list) ? list : []
    const registered = terminals.value.filter((item) => item.registered)
    const preferred = props.defaultAccount
    if (locked.value) {
      form.account = preferred
    } else {
      form.account =
        preferred && registered.some((item) => item.account === preferred)
          ? preferred
          : ''
    }
  } catch (e) {
    terminals.value = []
    form.account = locked.value ? props.defaultAccount : ''
    ElMessage.error(e.message || '加载终端列表失败')
  } finally {
    loadingTerminals.value = false
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    form.action = ACTIONS.some((item) => item.value === props.defaultAction)
      ? props.defaultAction
      : 'call'
    form.peer = '9002'
    form.body = ''
    loadTerminals()
  },
  { immediate: true }
)

async function submit() {
  if (!form.account) {
    ElMessage.warning('请先选择目标终端')
    return
  }
  const account = form.account.trim()
  if (form.action === 'call' && !form.peer.trim()) {
    ElMessage.warning('请输入主叫显示号码')
    return
  }
  if (form.action === 'sms' && !form.peer.trim()) {
    ElMessage.warning('请输入发送号码')
    return
  }
  if (form.action === 'sms') {
    const body = form.body.trim()
    if (!body || body.length > 70) {
      ElMessage.warning('短信正文需为 1-70 个字符')
      return
    }
  }
  submitting.value = true
  try {
    if (form.action === 'call') {
      await api.dial(account, form.peer.trim())
      ElMessage.success(`已向终端 ${account} 发起语音呼叫（主叫 ${form.peer.trim()}）`)
    } else if (form.action === 'sms') {
      await api.sendSms(account, form.peer.trim(), form.body.trim())
      ElMessage.success(`已向终端 ${account} 下发短信`)
    } else {
      await api.releaseTerminal(account)
      ElMessage.success(`已强制释放终端 ${account} 的注册资源`)
    }
    emit('success', { action: form.action, account })
    visible.value = false
  } catch (e) {
    ElMessage.error(e.message || '下发失败')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    v-model="visible"
    title="定向下发"
    width="520px"
    align-center
    :close-on-click-modal="false"
  >
    <div class="downlink-step">
      <div class="step-title">
        <span class="step-no">1</span>{{ locked ? '目标终端' : '选择目标终端' }}
      </div>
      <template v-if="locked">
        <div class="fixed-target" data-testid="fixed-target">
          <strong>{{ defaultAccount }}</strong>
          <span class="muted">
            {{ lockedTerminal ? (lockedTerminal.online ? '在线' : '离线') : '—' }}
            {{ lockedTerminal?.registered ? '· 已注册' : '· 未注册' }}
          </span>
          <em>当前打开的终端，不可切换</em>
        </div>
      </template>
      <template v-else>
        <el-select
          v-model="form.account"
          filterable
          placeholder="请选择已注册的目标终端"
          style="width: 100%"
        >
          <el-option
            v-for="item in registeredTerminals"
            :key="item.account"
            :label="`${item.account}${item.online ? '（在线）' : '（离线）'}`"
            :value="item.account"
          />
        </el-select>
        <div v-if="!loadingTerminals && !registeredTerminals.length" class="step-hint">
          暂无已注册终端，请先让终端完成网络注册。
        </div>
      </template>
    </div>

    <div class="downlink-step">
      <div class="step-title"><span class="step-no">2</span>选择下发动作</div>
      <div class="action-grid">
        <button
          v-for="item in ACTIONS"
          :key="item.value"
          type="button"
          class="action-card"
          :class="{ active: form.action === item.value }"
          @click="form.action = item.value"
        >
          <strong>{{ item.label }}</strong>
          <small>{{ item.desc }}</small>
        </button>
      </div>
    </div>

    <div class="downlink-step">
      <div class="step-title"><span class="step-no">3</span>配置下发参数</div>

      <template v-if="form.action === 'call'">
        <el-form label-position="top" class="downlink-form">
          <el-form-item label="主叫显示号码">
            <el-input
              v-model="form.peer"
              maxlength="15"
              clearable
              placeholder="请输入主叫显示号码，如 9002"
            />
          </el-form-item>
        </el-form>
        <div class="step-hint">终端须已注册、在线且处于空闲状态，下发后将收到模拟来电振铃。</div>
      </template>

      <template v-else-if="form.action === 'sms'">
        <el-form label-position="top" class="downlink-form">
          <el-form-item label="发送号码">
            <el-input
              v-model="form.peer"
              maxlength="15"
              clearable
              placeholder="请输入发送号码，如 9002"
            />
          </el-form-item>
          <el-form-item label="短信正文">
            <el-input
              v-model="form.body"
              type="textarea"
              :rows="3"
              maxlength="70"
              show-word-limit
              placeholder="请输入 1-70 个字符的短信内容"
            />
          </el-form-item>
        </el-form>
        <div class="step-hint">下发后目标终端将通过基站事件通道实时收到短信。</div>
      </template>

      <template v-else>
        <el-alert
          type="warning"
          :closable="false"
          show-icon
          title="强制释放将清空目标终端占用的卫星 / 波束 / 信道资源，并通知终端复位为未注册状态。"
        />
        <div class="step-hint">存在进行中的通话或数据连接时无法释放，请先挂断或断开后再操作。</div>
      </template>
    </div>

    <template #footer>
      <div class="downlink-footer">
        <span class="downlink-footer-tip">{{ footerTip }}</span>
        <div class="downlink-footer-actions">
          <el-button @click="visible = false">取消</el-button>
          <el-button
            :type="form.action === 'release' ? 'danger' : 'primary'"
            :loading="submitting"
            :disabled="!canSubmit"
            @click="submit"
          >
            {{ form.action === 'release' ? '确认释放' : '确认下发' }}
          </el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.downlink-step + .downlink-step {
  margin-top: 16px;
}

.fixed-target {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 12px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--panel-soft);
  font-size: 13px;
  color: var(--text);
}

.fixed-target strong {
  color: var(--brand-dark);
  font-size: 13px;
}

.fixed-target em {
  margin-left: auto;
  font-style: normal;
  font-size: 11px;
  color: var(--muted);
}

.step-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}

.step-no {
  display: inline-grid;
  place-items: center;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-size: 11px;
  font-weight: 700;
}

.action-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.action-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 9px 10px;
  border: 1px solid var(--border);
  border-radius: 6px;
  background: var(--panel-soft);
  text-align: left;
  font: inherit;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s, box-shadow 0.15s;
}

.action-card:hover {
  border-color: var(--brand);
}

.action-card strong {
  color: var(--text);
  font-size: 12px;
}

.action-card small {
  color: var(--muted);
  font-size: 11px;
  line-height: 1.45;
}

.action-card.active {
  border-color: var(--brand);
  background: var(--brand-soft);
  box-shadow: inset 0 0 0 1px var(--brand);
}

.action-card.active strong {
  color: var(--brand-dark);
}

.downlink-form :deep(.el-form-item) {
  margin-bottom: 10px;
}

.downlink-form :deep(.el-form-item__label) {
  margin-bottom: 4px;
  padding: 0;
  line-height: 18px;
  font-size: 12px;
  color: var(--muted);
}

.step-hint {
  color: var(--muted);
  font-size: 12px;
  line-height: 1.6;
}

.downlink-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.downlink-footer-tip {
  min-width: 0;
  color: var(--muted);
  font-size: 12px;
  text-align: left;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.downlink-footer-actions {
  display: flex;
  flex: none;
  gap: 8px;
}
</style>
