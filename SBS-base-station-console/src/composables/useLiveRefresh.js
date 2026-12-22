import { onBeforeUnmount, onMounted, watch } from 'vue'
import { streamState } from './useConsoleStream'

/**
 * 实时事件驱动刷新：收到基站实时事件后防抖刷新，另以低频兜底轮询保证最终一致。
 * @param {Function} load 刷新函数
 * @param {{ debounce?: number, fallback?: number }} options
 */
export function useLiveRefresh(load, options = {}) {
  const debounce = options.debounce ?? 350
  const fallback = options.fallback ?? 30000
  let debounceTimer = null
  let fallbackTimer = null

  watch(
    () => streamState.version,
    () => {
      if (debounceTimer) clearTimeout(debounceTimer)
      debounceTimer = setTimeout(() => {
        debounceTimer = null
        load()
      }, debounce)
    }
  )

  onMounted(() => {
    load()
    fallbackTimer = setInterval(() => load(), fallback)
  })

  onBeforeUnmount(() => {
    if (debounceTimer) clearTimeout(debounceTimer)
    if (fallbackTimer) clearInterval(fallbackTimer)
  })
}
