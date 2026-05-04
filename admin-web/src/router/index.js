import { createRouter, createWebHashHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const routes = [
  { path: '/login', component: () => import('../views/Login.vue'), meta: { public: true } },
  { path: '/', redirect: '/dashboard' },
  { path: '/dashboard', component: () => import('../views/Dashboard.vue') },
  { path: '/customers/:id', component: () => import('../views/CustomerDetail.vue') },
  { path: '/data-board', component: () => import('../views/DataBoard.vue') },
  { path: '/my-tasks', component: () => import('../views/EngineerBoard.vue') },
  { path: '/instruments/:id', component: () => import('../views/InstrumentDetail.vue') },
  { path: '/contracts/:id', component: () => import('../views/ContractDetail.vue') },
  { path: '/tasks', component: () => import('../views/Tasks.vue') },
  { path: '/tasks/:id', component: () => import('../views/TaskDetail.vue') },
  { path: '/calendar', component: () => import('../views/Calendar.vue') },
  { path: '/warehouse', component: () => import('../views/Warehouse.vue') },
  { path: '/procurement', component: () => import('../views/Procurement.vue') },
  { path: '/finance', component: () => import('../views/Finance.vue') },
  { path: '/knowledge', component: () => import('../views/Knowledge.vue') },
  { path: '/admin', component: () => import('../views/SystemAdmin.vue') },
  { path: '/employees', component: () => import('../views/Employees.vue') },
  { path: '/ai-lab', component: () => import('../views/AiLab.vue') },
  // 不在主菜单，但保留作为"全量管理视图"（从数据看板上的按钮进入）
  { path: '/instruments', component: () => import('../views/Instruments.vue') },
  { path: '/contracts', component: () => import('../views/Contracts.vue') },
  // 历史入口回跳
  { path: '/customers', redirect: '/dashboard' },
  { path: '/amc-customers', redirect: '/dashboard' },
  { path: '/amc-customers/:id', redirect: to => `/customers/${to.params.id}` },
  // 404
  { path: '/:pathMatch(.*)*', component: () => import('../views/NotFound.vue') },
]

const router = createRouter({ history: createWebHashHistory(), routes })

router.beforeEach((to, from, next) => {
  const auth = useAuthStore()
  if (to.meta.public) return next()
  if (!auth.isLoggedIn) return next({ path: '/login', query: { redirect: to.fullPath } })
  next()
})

export default router
