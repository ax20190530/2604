<script setup>
import { terminal, linkStatus } from '../stores/terminal'
</script>

<template>
  <div class="statusbar">
    <span class="status-item status-online">
      <span class="status-dot"></span>
      设备在线
    </span>
    <span class="status-item">本机终端 <b class="status-value">9001</b></span>
    <span class="status-item status-secondary">在用波束 —</span>
    <span class="status-item status-secondary">温度 <b class="status-value">36.2 °C</b></span>
    <span class="status-item status-value">{{ linkStatus }}</span>
    <span class="status-item readout">{{ terminal.clock }}</span>
  </div>
</template>
