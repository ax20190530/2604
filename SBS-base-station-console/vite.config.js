import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import path from 'node:path'

// 基站后端固定 3031；代理时移除 Origin，避免本地端口被 CORS 拦截
const apiProxy = {
  target: 'http://127.0.0.1:3031',
  changeOrigin: true,
  configure(proxy) {
    proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'))
  }
}

// 操作台实时事件通道（/ws/console-events）同样代理到基站 3031
const wsProxy = {
  target: 'ws://127.0.0.1:3031',
  ws: true,
  changeOrigin: true
}

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, 'src'),
    },
  },
  server: {
    host: true,
    port: 5174,
    proxy: {
      '/api': apiProxy,
      '/ws': wsProxy
    }
  },
  preview: {
    host: true,
    port: 4174,
    proxy: {
      '/api': apiProxy,
      '/ws': wsProxy
    }
  }
})
