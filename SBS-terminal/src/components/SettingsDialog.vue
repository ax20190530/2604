<script setup>
import { computed, reactive, ref, watch } from 'vue'
import AppDialog from './AppDialog.vue'
import { terminal, saveSettings, closeDialog } from '../stores/terminal'

const DEFAULTS = {
  IMSI: '901000000000001',
  'APN 地址': '',
  'APN 名称': '',
  'APN 类型': '默认',
  '软路由 IP': '',
  IMEI: '351000000000001',
  版本: '出口版',
  终端列表: '9001',
  '接收衰减（dB）': '',
  '发送功率（W）': '',
  时间同步源: 'GPS/北斗'
}

const simFields = [
  { key: 'IMSI', label: 'IMSI' },
  { key: 'APN 地址', label: 'APN 地址' },
  { key: 'APN 名称', label: 'APN 名称' },
  { key: 'APN 类型', label: 'APN 类型', options: ['默认', 'Streaming'] },
  { key: '软路由 IP', label: '软路由 IP' }
]

const deviceFields = [
  { key: 'IMEI', label: 'IMEI' },
  { key: '版本', label: '版本', options: ['出口版', '标准版'] },
  { key: '终端列表', label: '终端列表', options: ['9001'] },
  { key: '接收衰减（dB）', label: '接收衰减（dB）' },
  { key: '发送功率（W）', label: '发送功率（W）' },
  { key: '时间同步源', label: '时间同步源', options: ['GPS/北斗', '全球波束', '本机'] }
]

const tab = ref('sim')
const form = reactive({ ...DEFAULTS })
const keyFileName = ref('')

const open = computed({
  get: () => terminal.dialog.type === 'settings',
  set: (value) => {
    if (!value) closeDialog()
  }
})

const fields = computed(() => (tab.value === 'sim' ? simFields : deviceFields))

watch(
  () => terminal.dialog.type,
  (type) => {
    if (type !== 'settings') return
    tab.value = terminal.dialog.settingsTab || 'sim'
    Object.assign(form, DEFAULTS, terminal.config)
    keyFileName.value = ''
  }
)

function onKeyFile(event) {
  keyFileName.value = event.target.files?.[0]?.name || ''
  event.target.value = ''
}

function save() {
  saveSettings({ ...form })
}
</script>

<template>
  <AppDialog v-model="open" title="系统配置" :width="520">
    <div class="settings-tabs">
      <button class="filter-btn" type="button" :aria-pressed="tab === 'sim'" @click="tab = 'sim'">SIM 配置</button>
      <button class="filter-btn" type="button" :aria-pressed="tab === 'device'" @click="tab = 'device'">设备配置</button>
    </div>

    <form class="settings-form" @submit.prevent="save">
      <div v-for="field in fields" :key="field.key" class="settings-field">
        <label :for="`setting-${field.key}`">{{ field.label }}</label>
        <el-select
          v-if="field.options"
          :id="`setting-${field.key}`"
          v-model="form[field.key]"
          size="small"
        >
          <el-option v-for="option in field.options" :key="option" :label="option" :value="option" />
        </el-select>
        <el-input v-else :id="`setting-${field.key}`" v-model="form[field.key]" size="small" />
      </div>

      <div v-if="tab === 'sim'" class="settings-field is-wide">
        <label for="setting-keyfile">KI/OPC 加密文件</label>
        <input id="setting-keyfile" class="file-input" type="file" @change="onKeyFile" />
        <small v-if="keyFileName" class="compose-count">{{ keyFileName }}</small>
      </div>

      <div class="settings-actions">
        <button class="btn btn--primary" type="submit">保存配置</button>
      </div>
    </form>
  </AppDialog>
</template>
