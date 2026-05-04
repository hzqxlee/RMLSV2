import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

// H5 dev 模式下把 /api 代理到 cmuzi staging(和 admin-web 一致的思路)。
// 默认代理到 cmuzi:5173/api;本地后端跑起来时改成 localhost:8080 即可。
// APP 端不走这个代理,直接访问 http://www.cmuzi.com:5173/api(见 src/api/http.js)。
export default defineConfig({
  plugins: [uni()],
  server: {
    port: 5174, // 避开 admin-web 的 5173
    proxy: {
      '/api': {
        target: 'http://www.cmuzi.com:5173',
        changeOrigin: true,
      },
    },
  },
})
