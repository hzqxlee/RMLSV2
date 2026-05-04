import { defineStore } from 'pinia'

/**
 * auth store — 移动端登录状态、JWT token、当前用户。
 *
 * 对标 admin-web/src/stores/auth.js,但持久化用 uni.setStorageSync 而非 localStorage。
 * 登录接口和 R<T> 响应结构与 admin-web 完全一致,后端同一套。
 */
export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: '',
    user: null, // { id, username, realName, roles: ['BOSS'|'STAFF'|'ENGINEER'] }
  }),
  getters: {
    isLoggedIn: (s) => !!s.token,
    roles: (s) => s.user?.roles || [],
    isBoss: (s) => (s.user?.roles || []).includes('BOSS'),
    isStaff: (s) => (s.user?.roles || []).includes('STAFF'),
    isEngineer: (s) => (s.user?.roles || []).includes('ENGINEER'),
    roleLabel: (s) => {
      const rs = s.user?.roles || []
      if (rs.includes('BOSS')) return '老板'
      if (rs.includes('STAFF')) return '后勤'
      if (rs.includes('ENGINEER')) return '工程师'
      return ''
    },
    displayName: (s) => s.user?.realName || s.user?.username || '',
  },
  actions: {
    hydrate() {
      try {
        const t = uni.getStorageSync('rms.token')
        const u = uni.getStorageSync('rms.user')
        if (t) this.token = t
        if (u) this.user = typeof u === 'string' ? JSON.parse(u) : u
      } catch (_) {}
    },
    setSession(token, user) {
      this.token = token
      this.user = user
      try {
        uni.setStorageSync('rms.token', token)
        uni.setStorageSync('rms.user', user)
      } catch (_) {}
    },
    logout() {
      this.token = ''
      this.user = null
      try {
        uni.removeStorageSync('rms.token')
        uni.removeStorageSync('rms.user')
      } catch (_) {}
    },
  },
})
