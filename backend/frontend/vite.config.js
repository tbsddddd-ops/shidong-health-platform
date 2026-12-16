import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue2'
import path from 'path'

export default defineConfig({
  plugins: [vue()],
  resolve: { alias: { '@': path.resolve(__dirname, 'src') } },
  // 后端默认 8080；本机 8010~8109 被系统保留时可用 VITE_API_TARGET 指向实际端口（如 18080）。
  server: { port: 5173, proxy: { '/api': process.env.VITE_API_TARGET || 'http://localhost:8080' } },
  build: {
    outDir: 'dist',
    emptyOutDir: true
  },
  test: { environment: 'jsdom' }
})
