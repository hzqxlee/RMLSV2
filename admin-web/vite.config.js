import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

export default defineConfig({
  plugins: [
    vue(),
    // Element Plus 按需加载:扫描 <el-*> 模板使用,只打包实际用到的组件 + 对应样式。
    // 配合下面 main.js 不再 app.use(ElementPlus)。
    AutoImport({ resolvers: [ElementPlusResolver()] }),
    Components({ resolvers: [ElementPlusResolver()] }),
  ],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    // 把第三方库拆出独立 chunk,避免主 bundle 虚胖 1.2MB 且每次改业务代码都要重新加载。
    // 业务 view 仍按 route 动态 import 拆分(router 已做)。
    rollupOptions: {
      output: {
        // Element Plus 不再单独打一大块 —— 按需 import 后已经 tree-shake,让 Vite 自己分。
        manualChunks: {
          'element-plus-icons': ['@element-plus/icons-vue'],
          echarts: ['echarts', 'vue-echarts'],
          vendor: ['vue', 'vue-router', 'pinia', 'axios']
        }
      }
    },
    chunkSizeWarningLimit: 800
  },
  test: {
    environment: 'jsdom',
    globals: true
  }
})
