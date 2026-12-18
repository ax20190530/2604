import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import path from 'node:path'

// 代理时去掉 Origin，避免本地预览端口（如 4173）被后台 CORS 拦截
const apiProxy = {
  target: 'http://127.0.0.1:3030',
  changeOrigin: true,
  configure(proxy) {
    proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'))
  }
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
    port: 5173,
    proxy: {
      '/api': apiProxy
    }
  },
  preview: {
    host: true,
    port: 4173,
    proxy: {
      '/api': apiProxy
    }
  }
})
