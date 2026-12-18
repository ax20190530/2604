<script setup>
import { computed, ref } from 'vue'
import {
  terminal,
  voiceStates,
  togglePanel,
  setNumber,
  pressKey,
  dial,
  answerCall,
  rejectCall,
  hangup,
  pickAudioFile,
  elapsed
} from '../stores/terminal'

const fileInput = ref(null)
const keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '清空', '0', '⌫']
const recentPeers = [
  { peer: '9002', label: '指挥中心' },
  { peer: '9003', label: '值守终端' }
]

const badgeTone = computed(() => {
  if (terminal.state === 'incoming') return 'amber'
  if (terminal.state === 'active') return 'success'
  return 'blue'
})

function onAudioChange(event) {
  pickAudioFile(event.target.files?.[0])
  event.target.value = ''
}
</script>

<template>
  <section class="panel module">
    <h2>
      <button
        class="module-toggle"
        type="button"
        aria-controls="panel-phone"
        :aria-expanded="terminal.panels.phone"
        @click="togglePanel('phone')"
      >
        <span class="module-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M5 4h4l2 5-3 2a12 12 0 0 0 5 5l2-3 5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2Z" />
          </svg>
        </span>
        <span class="module-name">电话</span>
        <span class="module-meta">
          <span class="pill" :class="`pill--${badgeTone}`" aria-live="polite">{{ voiceStates[terminal.state] }}</span>
          <span class="module-arrow" aria-hidden="true">▾</span>
        </span>
      </button>
    </h2>

    <div v-show="terminal.panels.phone" id="panel-phone" class="module-body">
      <div v-if="terminal.state === 'idle'" class="phone-layout">
        <div>
          <label class="field-block">
            <span class="field-label">对端终端号</span>
            <el-input
              class="dial-number"
              :model-value="terminal.number"
              maxlength="15"
              inputmode="numeric"
              placeholder="输入终端号"
              @input="setNumber"
              @keyup.enter="dial"
            />
          </label>
          <div class="digits">
            <button
              v-for="key in keys"
              :key="key"
              class="digit-btn"
              :class="{ 'is-fn': key === '清空' || key === '⌫' }"
              type="button"
              @click="pressKey(key)"
            >
              {{ key }}
            </button>
          </div>
          <button class="btn btn--success call-btn" type="button" :disabled="!terminal.number.trim()" @click="dial">
            拨号
          </button>
        </div>

        <div>
          <div class="side-block">
            <h3 class="side-title">常用终端</h3>
            <div class="recent-list">
              <button
                v-for="item in recentPeers"
                :key="item.peer"
                class="recent-btn"
                type="button"
                @click="setNumber(item.peer)"
              >
                <b>{{ item.peer }}</b>
                <span>{{ item.label }}</span>
              </button>
            </div>
          </div>

          <div class="voice-demo">
            <span class="field-label">语音演示</span>
            <div class="row">
              <button class="btn btn--sm" type="button" @click="fileInput?.click()">选取音频</button>
            </div>
            <small class="voice-name">{{ terminal.audioName || '当前使用本地示例话音' }}</small>
            <input ref="fileInput" type="file" accept="audio/*,.wav" hidden @change="onAudioChange" />
          </div>
        </div>
      </div>

      <div v-else class="call-state">
        <span class="pill" :class="`pill--${badgeTone}`">
          <span class="pill-dot"></span>
          {{ voiceStates[terminal.state] }}
        </span>
        <strong class="state-peer">{{ terminal.peer }}</strong>
        <span class="state-desc">
          {{ terminal.state === 'active' ? `${terminal.direction} · ${elapsed}` : '对端终端呼入' }}
        </span>
        <div v-if="terminal.state === 'incoming'" class="row">
          <button class="btn btn--success" type="button" @click="answerCall">接听</button>
          <button class="btn btn--danger" type="button" @click="rejectCall">拒接</button>
          <button class="btn" type="button" @click="fileInput?.click()">更换话音</button>
        </div>
        <div v-else class="row">
          <button class="btn btn--danger is-solid" type="button" @click="hangup">挂断通话</button>
        </div>
        <input ref="fileInput" type="file" accept="audio/*,.wav" hidden @change="onAudioChange" />
      </div>
    </div>
  </section>
</template>
