<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { api, saveSession } from '../api/client'
import { useTheme } from '../composables/useTheme'

const emit = defineEmits(['login'])
const { isDark, toggleTheme } = useTheme()

/* 基站操作台仅设管理员一个登录身份 */
const ROLE = {
  no: 'BS-01',
  en: 'ADMIN',
  label: '管理员',
  hint: '管理员登录后进入「基站运行控制台」'
}

const account = ref('base01')
const password = ref('demo1234')
const showPassword = ref(false)
const errors = reactive({ account: '', password: '', form: '' })
const shaking = ref(false)
const loading = ref(false)
const success = ref(false)
const accountInput = ref(null)

const busy = computed(() => loading.value || success.value)
const pillText = computed(() => {
  if (success.value) return '身份核验通过'
  return loading.value ? '正在核验身份' : '等待身份核验'
})

const now = ref(new Date())
let timer = null

onMounted(() => {
  timer = setInterval(() => {
    now.value = new Date()
  }, 1000)
  accountInput.value?.focus()
})

onBeforeUnmount(() => clearInterval(timer))

const pad = (value) => String(value).padStart(2, '0')
const clockTime = computed(
  () => `${pad(now.value.getHours())}:${pad(now.value.getMinutes())}:${pad(now.value.getSeconds())}`
)
const meridiem = computed(() => (now.value.getHours() < 12 ? 'AM' : 'PM'))
const clockDate = computed(
  () => `${now.value.getFullYear()}-${pad(now.value.getMonth() + 1)}-${pad(now.value.getDate())}`
)
const clockWeek = computed(() => `星期${'日一二三四五六'[now.value.getDay()]}`)
const clockZone = computed(() => {
  const offset = -now.value.getTimezoneOffset()
  const sign = offset >= 0 ? '+' : '-'
  const absolute = Math.abs(offset)
  return `UTC${sign}${pad(Math.floor(absolute / 60))}:${pad(absolute % 60)}`
})
const clockProgress = computed(() => {
  const date = now.value
  return `${(((date.getSeconds() + date.getMilliseconds() / 1000) / 60) * 100).toFixed(2)}%`
})

const bars = Array.from({ length: 32 }, (_, index) => {
  const wave = Math.abs(Math.sin(index * 0.55) * Math.cos(index * 0.21))
  return {
    height: `${Math.round(16 + wave * 74)}%`,
    delay: `${-((index % 14) * 0.09).toFixed(2)}s`
  }
})

function clearErrors() {
  errors.account = ''
  errors.password = ''
  errors.form = ''
}

function shake() {
  shaking.value = true
  setTimeout(() => {
    shaking.value = false
  }, 420)
}

async function submit() {
  if (busy.value) return
  clearErrors()
  const value = account.value.trim()
  if (!value) {
    errors.account = '请输入账号'
    accountInput.value?.focus()
    return
  }
  if (!password.value) {
    errors.password = '请输入密码'
    return
  }

  loading.value = true
  try {
    const data = await api.login(value, password.value)
    saveSession(data.token, data.account)
    loading.value = false
    success.value = true
    await new Promise((resolve) => setTimeout(resolve, 650))
    emit('login', data)
  } catch (e) {
    loading.value = false
    errors.form = e.message || '账号或密码不正确'
    shake()
    accountInput.value?.focus()
  }
}
</script>

<template>
  <div class="rlg-page" :class="{ 'is-dark': isDark, 'is-loading': loading }">
    <div class="rlg-scene" aria-hidden="true">
      <div class="rlg-grid"></div>
      <div class="rlg-glow"></div>

      <div class="rlg-radar">
        <span class="rlg-ring" style="width: 24%; height: 24%"></span>
        <span class="rlg-ring" style="width: 48%; height: 48%"></span>
        <span class="rlg-ring" style="width: 72%; height: 72%"></span>
        <span class="rlg-ring" style="width: 96%; height: 96%"></span>
        <span class="rlg-sweep"></span>
        <i class="rlg-contact c1"></i>
        <i class="rlg-contact c2"></i>
        <i class="rlg-contact c3"></i>
      </div>

      <div class="rlg-spectrum">
        <i v-for="(bar, index) in bars" :key="index" :style="{ '--h': bar.height, animationDelay: bar.delay }"></i>
      </div>

      <span class="rlg-scan"></span>
      <div class="rlg-noise"></div>
      <div class="rlg-vignette"></div>
    </div>

    <main class="rlg-console">
      <aside class="rlg-brand">
        <div class="rlg-brand-head">
          <span class="rlg-chip">
            <i class="rlg-chip-dot"></i>
            SBS · BASE STATION
          </span>
          <span class="rlg-secure">SECURE / FH</span>
        </div>

        <h1 class="rlg-title">
          <span>SBS</span>
          <small>基站运行控制台</small>
        </h1>
        <p class="rlg-desc">运行态势 · 审批授权 · 通信业务 · 告警日志，一屏掌控基站运行状态</p>

        <div class="rlg-clock">
          <span class="rlg-clock-label">本地时间 / LOCAL TIME</span>
          <strong class="rlg-clock-value">{{ clockTime }}<em>{{ meridiem }}</em></strong>
          <span class="rlg-clock-meta">
            <b>{{ clockDate }}</b>
            <i></i>
            <span>{{ clockWeek }}</span>
            <i></i>
            <span>{{ clockZone }}</span>
          </span>
          <span class="rlg-clock-progress"><i :style="{ width: clockProgress }"></i></span>
        </div>

        <div class="rlg-status">
          <span class="rlg-status-label">接入状态 / LINK STATUS</span>
          <span class="rlg-pill"><i></i><span>{{ pillText }}</span></span>
          <span class="rlg-status-note">SECURE ACCESS READY</span>
        </div>
      </aside>

      <section class="rlg-card" :class="{ 'is-shaking': shaking }" aria-label="登录">
        <i class="rlg-corner tl"></i>
        <i class="rlg-corner tr"></i>
        <i class="rlg-corner bl"></i>
        <i class="rlg-corner br"></i>
        <i class="rlg-topline"></i>

        <header class="rlg-card-status">
          <span class="rlg-leds" aria-hidden="true">
            <i class="rlg-led pwr"></i>
            <i class="rlg-led link"></i>
            <i class="rlg-led crypt"></i>
          </span>
          <span class="rlg-status-text">BASE STATION · SECURE ACCESS</span>
          <span class="rlg-status-code">SYSTEM READY</span>
        </header>

        <div class="rlg-card-head">
          <p class="rlg-eyebrow">IDENTITY VERIFICATION</p>
          <h2>接入基站运行控制台</h2>
          <p class="rlg-subtitle">使用管理员身份完成身份核验</p>
        </div>

        <div class="rlg-switch rlg-switch--single" aria-label="登录身份">
          <div class="rlg-ch active is-static" role="presentation">
            <span class="rlg-ch-top">
              <span class="rlg-ch-no">{{ ROLE.no }}</span>
              <span class="rlg-ch-en">{{ ROLE.en }}</span>
            </span>
            <span class="rlg-ch-name">{{ ROLE.label }}</span>
          </div>
        </div>

        <form class="rlg-form" novalidate @submit.prevent="submit">
          <label class="rlg-field">
            <span class="rlg-field-label">账号 <em>ACCOUNT</em></span>
            <span class="rlg-input-wrap" :class="{ 'has-error': errors.account }">
              <svg class="rlg-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" aria-hidden="true">
                <circle cx="8" cy="5.4" r="2.6" />
                <path d="M2.9 13.4c.5-2.5 2.6-4 5.1-4s4.6 1.5 5.1 4" />
              </svg>
              <input
                ref="accountInput"
                v-model="account"
                type="text"
                autocomplete="username"
                spellcheck="false"
                placeholder="请输入账号"
                :disabled="busy"
                @input="errors.account = ''; errors.form = ''"
              />
            </span>
            <span v-if="errors.account" class="rlg-field-error">{{ errors.account }}</span>
          </label>

          <label class="rlg-field">
            <span class="rlg-field-label">密码 <em>PASSWORD</em></span>
            <span class="rlg-input-wrap" :class="{ 'has-error': errors.password }">
              <svg class="rlg-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" aria-hidden="true">
                <rect x="3" y="7" width="10" height="6.5" rx="1" />
                <path d="M5.5 7V5.4a2.5 2.5 0 0 1 5 0V7" />
              </svg>
              <input
                v-model="password"
                :type="showPassword ? 'text' : 'password'"
                autocomplete="current-password"
                placeholder="请输入密码"
                :disabled="busy"
                @input="errors.password = ''; errors.form = ''"
              />
              <button
                type="button"
                class="rlg-pwd-toggle"
                :title="showPassword ? '隐藏密码' : '显示密码'"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                :aria-pressed="showPassword"
                @click="showPassword = !showPassword"
              >
                <svg class="rlg-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" aria-hidden="true">
                  <path d="M1.6 8S4 3.8 8 3.8 14.4 8 14.4 8 12 12.2 8 12.2 1.6 8 1.6 8z" />
                  <circle cx="8" cy="8" r="1.9" />
                  <path v-if="showPassword" d="M2.4 2.4l11.2 11.2" />
                </svg>
              </button>
            </span>
            <span v-if="errors.password" class="rlg-field-error">{{ errors.password }}</span>
          </label>

          <p class="rlg-role-tip">{{ ROLE.hint }}</p>

          <p v-if="errors.form" class="rlg-form-error" role="alert">{{ errors.form }}</p>

          <button type="submit" class="rlg-submit" :disabled="busy">
            <svg
              v-if="!busy"
              class="rlg-icon"
              viewBox="0 0 16 16"
              fill="none"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="M9 2.5h3.7v11H9" />
              <path d="M2.4 8h8" />
              <path d="M7.4 4.9 10.5 8l-3.1 3.1" />
            </svg>
            <span v-if="loading" class="rlg-spinner"></span>
            <span class="rlg-submit-text">{{ success ? '链路已建立' : loading ? '链路建立中' : '接入基站控制台' }}</span>
            <span v-if="loading" class="rlg-dots"><i></i><i></i><i></i></span>
          </button>
        </form>

        <footer class="rlg-foot">
          <span>© 2026 SBS</span>
          <span class="rlg-foot-link"><i></i> LINK · SECURE</span>
        </footer>
      </section>
    </main>

    <button
      type="button"
      class="rlg-theme"
      :aria-label="isDark ? '切换为亮色模式' : '切换为暗色模式'"
      @click="toggleTheme"
    >
      <svg class="rlg-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" aria-hidden="true">
        <template v-if="isDark">
          <circle cx="8" cy="8" r="2.8" />
          <path d="M8 1.2v1.5M8 13.3v1.5M1.2 8h1.5M13.3 8h1.5M3.2 3.2l1.1 1.1M11.7 11.7l1.1 1.1M12.8 3.2l-1.1 1.1M4.3 11.7l-1.1 1.1" />
        </template>
        <path v-else d="M13 9.6A5.6 5.6 0 0 1 6.4 3a5.6 5.6 0 1 0 6.6 6.6z" />
      </svg>
      <span>{{ isDark ? '亮色模式' : '暗色模式' }}</span>
    </button>
  </div>
</template>

<style src="../styles/login-tactical.css"></style>

<style scoped>
.rlg-switch--single {
  display: block;
}

.rlg-switch--single .rlg-ch {
  width: 100%;
  cursor: default;
}
</style>
