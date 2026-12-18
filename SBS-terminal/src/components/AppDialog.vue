<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '' },
  width: { type: [String, Number], default: 460 }
})

const emit = defineEmits(['update:modelValue'])

const panelRef = ref(null)
const closeRef = ref(null)

const dialogWidth = computed(() => (typeof props.width === 'number' ? `${props.width}px` : props.width))

function close() {
  emit('update:modelValue', false)
}

function onKeydown(event) {
  if (event.key === 'Escape' && props.modelValue) {
    event.preventDefault()
    close()
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    nextTick(() => {
      const focusable = panelRef.value?.querySelector(
        'input, textarea, select, button:not(.dialog-close), [tabindex]:not([tabindex="-1"])'
      )
      ;(focusable || closeRef.value)?.focus()
    })
  }
)

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <Teleport to="body">
    <Transition name="dialog-fade">
      <div v-if="modelValue" class="dialog-overlay" @mousedown.self="close">
        <section ref="panelRef" class="jtrs-dialog" role="dialog" aria-modal="true" :style="{ width: dialogWidth }">
          <header class="dialog-header">
            <h2 class="dialog-title">{{ title }}</h2>
            <button ref="closeRef" class="dialog-close" type="button" aria-label="关闭此对话框" @click="close">×</button>
          </header>
          <div class="dialog-body">
            <slot />
          </div>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>
