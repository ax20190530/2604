import { ref } from 'vue'

const STORAGE_KEY = 'jtrs-theme'
const isDark = ref(false)

function apply(dark) {
  const root = document.documentElement
  root.classList.toggle('dark', dark)
  root.classList.toggle('dark-theme', dark)
  localStorage.setItem(STORAGE_KEY, dark ? 'dark' : 'light')
}

export function initTheme() {
  isDark.value = localStorage.getItem(STORAGE_KEY) === 'dark'
  apply(isDark.value)
}

export function useTheme() {
  function toggleTheme() {
    isDark.value = !isDark.value
    apply(isDark.value)
  }

  return { isDark, toggleTheme }
}
