<script setup>
import { computed } from 'vue'
import { terminal, rateOptions, togglePanel, toggleRate } from '../stores/terminal'

const activeRows = computed(() =>
  rateOptions
    .filter((rate) => terminal.connectedRates.includes(rate))
    .map((rate) => ({ rate, apn: 'BGAN.INMARSAT.COM' }))
)
</script>

<template>
  <section class="panel module">
    <h2>
      <button
        class="module-toggle"
        type="button"
        aria-controls="panel-data"
        :aria-expanded="terminal.panels.data"
        @click="togglePanel('data')"
      >
        <span class="module-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <ellipse cx="12" cy="6" rx="8" ry="3" />
            <path d="M4 6v6c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6" />
          </svg>
        </span>
        <span class="module-name">数据连接</span>
        <span class="module-meta">
          <span class="pill pill--blue">{{ terminal.connectedRates.length }} 路已连接</span>
          <span class="module-arrow" aria-hidden="true">▾</span>
        </span>
      </button>
    </h2>

    <div v-show="terminal.panels.data" id="panel-data" class="module-body">
      <div class="stack">
        <h3>Streaming 连接</h3>
        <div class="rate-grid">
          <div
            v-for="rate in rateOptions"
            :key="rate"
            class="rate-card"
            :class="{ 'is-connected': terminal.connectedRates.includes(rate) }"
          >
            <span class="rate-card-label">Streaming</span>
            <span class="rate-card-value">{{ rate }} kbps</span>
            <span class="pill" :class="terminal.connectedRates.includes(rate) ? 'pill--success' : 'pill--blue'">
              {{ terminal.connectedRates.includes(rate) ? '已连接' : '未连接' }}
            </span>
            <button
              class="btn"
              :class="terminal.connectedRates.includes(rate) ? '' : 'btn--primary'"
              type="button"
              :aria-label="`${terminal.connectedRates.includes(rate) ? '断开' : '连接'} ${rate} kbps`"
              @click="toggleRate(rate)"
            >
              {{ terminal.connectedRates.includes(rate) ? '断开' : '连接' }}
            </button>
          </div>
        </div>

        <h3>当前连接</h3>
        <div class="table-scroll" style="padding: 0">
          <table class="data-table data-table--compact">
            <colgroup>
              <col />
              <col style="width: 92px" />
              <col style="width: 150px" />
              <col style="width: 76px" />
              <col style="width: 68px" />
            </colgroup>
            <thead>
              <tr>
                <th>业务</th>
                <th>速率</th>
                <th>APN</th>
                <th>状态</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in activeRows" :key="row.rate">
                <td>{{ row.rate }} Streaming</td>
                <td class="readout">{{ row.rate }} kbps</td>
                <td>{{ row.apn }}</td>
                <td><span class="pill pill--success">已连接</span></td>
                <td>
                  <button class="btn btn--sm btn--danger" type="button" @click="toggleRate(row.rate)">断开</button>
                </td>
              </tr>
              <tr v-if="!activeRows.length">
                <td colspan="5" class="cell-empty" style="height: 56px">暂无活动数据连接</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </section>
</template>
