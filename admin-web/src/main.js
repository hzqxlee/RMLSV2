import { createApp } from 'vue'
import { createPinia } from 'pinia'
import router from './router'
// Element Plus 组件 + CSS 由 unplugin-vue-components 按需注入(见 vite.config.js)。
// 这里不再 app.use(ElementPlus),也不 import index.css — 只用到的那些会自动 tree-shake 进来。
// 只在 <script setup> 里需要用 ElMessage/ElMessageBox 时手动 import,
// unplugin-auto-import 也会帮忙自动 import(保留显式 import 也 OK,幂等)。
// ElMessage/ElMessageBox 是函数式服务,不会被模板扫描到,样式需要显式引入。
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'

// 只导入实际用到的 29 个图标,避免整个 icons-vue 包(800+ 图标)进主 bundle。
// 新加图标前,先 grep 一下:LC_ALL=C.UTF-8 grep -rho '<[A-Z][A-Za-z0-9]+' src --include='*.vue' | sort -u
import {
  ArrowDown, Bell, Box, Calendar, DataBoard, Delete, Document, DocumentChecked, Download, Edit,
  InfoFilled, LocationInformation, Lock, MagicStick, Minus, Money, Moon, Phone,
  Plus, Printer, Reading, Refresh, Search, Setting, ShoppingCart, Sunny,
  SwitchButton, Tickets, Upload, UploadFilled, User, UserFilled, VideoPause, VideoPlay
} from '@element-plus/icons-vue'
import App from './App.vue'
import { useAuthStore } from './stores/auth'

const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
app.use(router)
const icons = { ArrowDown, Bell, Box, Calendar, DataBoard, Delete, Document, DocumentChecked, Download, Edit,
  InfoFilled, LocationInformation, Lock, MagicStick, Minus, Money, Moon, Phone,
  Plus, Printer, Reading, Refresh, Search, Setting, ShoppingCart, Sunny,
  SwitchButton, Tickets, Upload, UploadFilled, User, UserFilled, VideoPause, VideoPlay }
for (const [name, component] of Object.entries(icons)) {
  app.component(name, component)
}

// 启动时把已存的 token 挂到 axios 默认头（页面刷新后恢复会话）
useAuthStore(pinia).hydrate()

app.mount('#app')
