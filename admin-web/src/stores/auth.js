import { defineStore } from 'pinia'
import axios from 'axios'

const TOKEN_KEY = 'rms.token'
const USER_KEY = 'rms.user'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: JSON.parse(localStorage.getItem(USER_KEY) || 'null'),
  }),
  getters: {
    isLoggedIn: s => !!s.token,
    roles: s => s.user?.roles || [],
    hasRole() { return r => this.roles.includes(r) },
    canManage() { return this.hasRole('BOSS') || this.hasRole('STAFF') },
    isBoss() { return this.hasRole('BOSS') },
    isEngineer() { return this.hasRole('ENGINEER') && !this.canManage },
    roleLabel: s => {
      const r = (s.user?.roles || [])[0]
      return ({ BOSS: '老板', STAFF: '后勤', ENGINEER: '工程师', CUSTOMER: '客户' }[r] || r || '')
    },
  },
  actions: {
    setToken(token) {
      this.token = token || ''
      if (token) {
        localStorage.setItem(TOKEN_KEY, token)
        axios.defaults.headers.common['Authorization'] = 'Bearer ' + token
      } else {
        localStorage.removeItem(TOKEN_KEY)
        delete axios.defaults.headers.common['Authorization']
      }
    },
    setUser(user) {
      this.user = user || null
      if (user) localStorage.setItem(USER_KEY, JSON.stringify(user))
      else localStorage.removeItem(USER_KEY)
    },
    login(token, user) {
      this.setToken(token)
      this.setUser(user)
    },
    logout() {
      this.setToken('')
      this.setUser(null)
    },
    // 应用启动时把已存在的 token 挂到 axios 默认头（刷新页面后恢复）
    hydrate() {
      if (this.token) axios.defaults.headers.common['Authorization'] = 'Bearer ' + this.token
    },
  },
})
