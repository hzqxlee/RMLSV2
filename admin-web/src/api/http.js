import axios from 'axios'
import { ElMessage } from 'element-plus'

const http = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 请求拦截：注入 Authorization
http.interceptors.request.use(config => {
  const t = localStorage.getItem('rms.token')
  if (t) config.headers['Authorization'] = 'Bearer ' + t
  return config
})

// 响应拦截：统一解包 + 401 清理
http.interceptors.response.use(
  res => {
    const d = res.data
    if (d && d.code !== 0) {
      ElMessage.error(d.msg || '请求失败')
      return Promise.reject(d)
    }
    return d.data
  },
  err => {
    if (err?.response?.status === 401) {
      // 清 token 跳登录
      localStorage.removeItem('rms.token')
      localStorage.removeItem('rms.user')
      delete axios.defaults.headers.common['Authorization']
      if (!location.hash.startsWith('#/login')) {
        ElMessage.warning(err.response.data?.msg || '登录已过期，请重新登录')
        location.hash = '#/login'
      }
      return Promise.reject(err)
    }
    ElMessage.error(err.message || '网络异常')
    return Promise.reject(err)
  }
)

export default http
