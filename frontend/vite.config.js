import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const previewBackend = process.env.TAKEOUT_PREVIEW_BACKEND
const previewTarget = previewBackend ? new URL(previewBackend) : null
const backendProxy = () => previewTarget
  ? {
      target: previewTarget.origin,
      changeOrigin: true,
      rewrite: (path) => previewTarget.pathname.replace(/\/$/, '') + path,
      // A visual preview can read shared demo data without writing to it.
      bypass: (request) => ['GET', 'HEAD'].includes(request.method) ? undefined : false,
    }
  : { target: 'http://localhost:8080', changeOrigin: true }

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  // 联调代理：后端 8080 未配置 CORS，前端 dev 请求统一走本代理转发。
  server: {
    proxy: {
      // 显式启用时将 V2 路由转给 mock。只读预览统一使用远端代理策略。
      ...(!previewTarget && process.env.VITE_USE_V2_MOCK === 'true' && { '/api/v2': {
        target: 'http://localhost:8090',
        changeOrigin: true,
      } }),
      '/api': backendProxy(),
      // 上传后的图片由后端在 /uploads/** 提供；不代理会被 dev server 当成路由回退成 index.html。
      '/uploads': backendProxy(),
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.js'],
    coverage: {
      provider: 'v8',
      include: ['src/**/*.{js,vue}'],
      exclude: ['src/test/**'],
    },
  },
})

