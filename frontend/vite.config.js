import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const proxy = {
    '/api': {
      target: process.env.VITE_PROXY_TARGET || env.VITE_PROXY_TARGET || 'http://localhost:8080',
      changeOrigin: true
    }
  }

  return {
    plugins: [
      vue(),
      ...(mode === 'test' ? [] : [Components({
        resolvers: [ElementPlusResolver({ importStyle: 'css' })]
      })])
    ],
    server: { port: 5173, proxy },
    preview: { port: 4173, host: '127.0.0.1', proxy },
    test: {
      environment: 'jsdom',
      setupFiles: ['./tests/setup.js'],
      include: ['tests/**/*.test.js']
    }
  }
})
