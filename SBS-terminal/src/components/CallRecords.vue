<script setup>
import {
  terminal,
  filteredRecords,
  openRecord,
  peerLabel,
  recordKindClass,
  recordStatusTone,
  recordSummary
} from '../stores/terminal'

const types = [
  { value: '电话', label: '电话' },
  { value: '短信', label: '短信' },
  { value: '数据', label: '数据' }
]
</script>

<template>
  <section class="panel ledger-panel">
    <header class="panel-header">
      <span class="panel-title">通信记录 · 统一通信台账</span>
      <span class="panel-tools">
        <span class="panel-subtitle">ACTIVITY LEDGER</span>
      </span>
    </header>

    <div class="ledger-toolbar">
      <el-select
        v-model="terminal.ledgerKind"
        size="small"
        class="ledger-select"
        placeholder="全部类型"
        aria-label="筛选通信类型"
      >
        <el-option label="全部类型" value="" />
        <el-option v-for="type in types" :key="type.value" :label="type.label" :value="type.value" />
      </el-select>

      <el-select
        v-model="terminal.ledgerDirection"
        size="small"
        class="ledger-select"
        placeholder="全部方向"
        aria-label="筛选通信方向"
      >
        <el-option label="全部方向" value="" />
        <el-option label="呼入" value="呼入" />
        <el-option label="呼出" value="呼出" />
      </el-select>

      <el-input
        v-model="terminal.ledgerQuery"
        size="small"
        clearable
        class="ledger-search-input"
        placeholder="搜索终端、事件或状态"
        aria-label="搜索通信记录"
      />

      <small class="ledger-count">共 {{ filteredRecords.length }} 条</small>
    </div>

    <div class="table-scroll">
      <table class="data-table data-table--bordered">
        <colgroup>
          <col style="width: 160px" />
          <col style="width: 76px" />
          <col />
          <col style="width: 84px" />
          <col style="width: 88px" />
          <col style="width: 116px" />
        </colgroup>
        <thead>
          <tr>
            <th>时间</th>
            <th>类型</th>
            <th>事件</th>
            <th>对端 / 速率</th>
            <th>状态</th>
            <th>详情</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in filteredRecords" :key="row.id" data-record @click="openRecord(row.id)">
            <td class="readout">{{ row.time }}</td>
            <td>
              <span class="ledger-kind">
                <svg
                  class="ledger-icon"
                  :class="recordKindClass(row.type)"
                  viewBox="0 0 24 24"
                  aria-hidden="true"
                >
                  <path
                    v-if="row.type === '电话'"
                    fill="currentColor"
                    d="M6.62 10.79a15.05 15.05 0 0 0 6.59 6.59l2.2-2.2a1 1 0 0 1 1.02-.24c1.12.37 2.33.57 3.57.57a1 1 0 0 1 1 1V20a1 1 0 0 1-1 1C10.61 21 3 13.39 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1c0 1.24.2 2.45.57 3.57a1 1 0 0 1-.24 1.02l-2.21 2.2z"
                  />
                  <path
                    v-else-if="row.type === '短信'"
                    fill="currentColor"
                    d="M20 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2zm0 4.24-8 4.76-8-4.76V6l8 4.76L20 6v2.24z"
                  />
                  <path
                    v-else
                    fill="currentColor"
                    d="M3 17h3v4H3v-4zm5-5h3v9H8v-9zm5-4h3v13h-3V8zm5-5h3v18h-3V3z"
                  />
                </svg>
                {{ row.type }}
              </span>
            </td>
            <td>{{ row.direction === '—' ? row.event : `${row.direction} · ${row.event}` }}</td>
            <td>{{ peerLabel(row.peer) }}</td>
            <td>
              <span class="pill" :class="`pill--${recordStatusTone(row.status)}`">{{ row.status }}</span>
            </td>
            <td>
              <button
                class="record-action"
                type="button"
                :aria-label="`查看 ${row.type}：${row.event}，${row.peer}，${row.time}`"
                @click.stop="openRecord(row.id)"
              >
                {{ recordSummary(row) }}
              </button>
            </td>
          </tr>
          <tr v-if="!filteredRecords.length">
            <td colspan="6" class="cell-empty">
              {{ terminal.activity.length ? '暂无匹配记录' : '暂无通信记录' }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
