import { createSSRApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'

export function createApp() {
  const app = createSSRApp(App)
  app.use(createPinia())
  // NOTE: 不要在这里 hydrate token。此时 uni-h5 plugin 尚未 app.use(),
  // uni.getStorageSync 为 undefined,会崩。挪到 App.vue 的 onLaunch 中执行。
  return { app }
}
