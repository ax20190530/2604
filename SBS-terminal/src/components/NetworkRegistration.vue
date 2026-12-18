<script setup>
import { computed } from 'vue'
import {
  terminal,
  regStates,
  togglePanel,
  submitRegistration,
  registrationFacts
} from '../stores/terminal'

const badgeTone = computed(() => {
  if (terminal.registration === 'failed') return 'amber'
  if (terminal.registration === 'ready') return 'success'
  return 'blue'
})

const registerLabel = computed(() => {
  if (terminal.registration === 'ready') return '已注册'
  if (terminal.registration === 'pending') return '注册中…'
  if (terminal.registration === 'failed') return '重新注册'
  return '注册'
})

// 注册成功与注册中都不允许再点：重新注册只能由后台重置注册状态
const registerDisabled = computed(
  () => terminal.registration === 'ready' || terminal.registration === 'pending'
)

function handleRegister() {
  return submitRegistration()
}

const attached = computed(() => terminal.registration === 'ready')
const facts = computed(() => registrationFacts())
</script>

<template>
  <section class="panel module">
    <h2>
      <button
        class="module-toggle"
        type="button"
        aria-controls="panel-reg"
        :aria-expanded="terminal.panels.reg"
        @click="togglePanel('reg')"
      >
        <span class="module-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M4 18V9M9 18V5M14 18v-6M19 18V7" />
            <path d="M3 21h18" />
          </svg>
        </span>
        <span class="module-name">网络注册</span>
        <span class="module-meta">
          <span class="pill" :class="`pill--${badgeTone}`">{{ regStates[terminal.registration] }}</span>
          <span class="module-arrow" aria-hidden="true">▾</span>
        </span>
      </button>
    </h2>

    <div v-show="terminal.panels.reg" id="panel-reg" class="module-body">
      <small class="reg-updated">
        {{ terminal.syncTime ? `最近更新 ${terminal.syncTime} · 模拟推送` : '等待终端状态推送' }}
      </small>

      <div class="reg-status-grid">
        <div class="reg-status-box">
          <span class="status-dot" :style="{ color: attached ? 'var(--status-success)' : 'var(--status-warning)' }"></span>
          <span>网络：{{ regStates[terminal.registration] }}</span>
        </div>
        <div class="reg-status-box">
          <span class="status-dot" :style="{ color: attached ? 'var(--status-success)' : 'var(--status-warning)' }"></span>
          <span>PS：{{ attached ? '已附着' : '未附着' }}</span>
        </div>
        <div class="reg-status-box">
          <span class="status-dot" :style="{ color: attached ? 'var(--status-success)' : 'var(--status-warning)' }"></span>
          <span>CS：{{ attached ? '已附着' : '未附着' }}</span>
        </div>
      </div>

      <p v-if="terminal.registration === 'failed'" class="reg-error" role="alert">
        本次注册未收到网络响应，请重试。
      </p>

      <div class="reg-facts">
        <dl class="reg-fact-col">
          <div v-for="[label, value] in facts.left" :key="label" class="reg-field">
            <dt>{{ label }}</dt>
            <dd :class="{ readout: label === '信号强度' }">{{ value }}</dd>
          </div>
        </dl>
        <dl class="reg-fact-col">
          <div v-for="[label, value] in facts.right" :key="label" class="reg-field">
            <dt>{{ label }}</dt>
            <dd>{{ value }}</dd>
          </div>
        </dl>
      </div>

      <div class="reg-footer">
        <details class="device-ids">
          <summary>更多信息（IMEI / IMSI）</summary>
          <dl class="device-info">
            <div>
              <dt>IMEI</dt>
              <dd>351000000000001</dd>
            </div>
            <div>
              <dt>IMSI</dt>
              <dd>901000000000001</dd>
            </div>
          </dl>
          <label class="failure-choice">
            <input v-model="terminal.failNext" type="checkbox" />
            模拟下次注册失败
          </label>
        </details>
        <div class="reg-actions">
          <button
            class="btn btn--primary"
            type="button"
            :disabled="registerDisabled"
            @click="handleRegister"
          >
            {{ registerLabel }}
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
