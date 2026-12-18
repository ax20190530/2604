<script setup>
import { terminal } from '../stores/terminal'
</script>

<template>
  <transition name="toast-fade">
    <div v-if="terminal.toast.visible" class="toast" role="status">
      {{ terminal.toast.message }}
    </div>
  </transition>
</template>
