// RMSV2 移动端 HTTP 客户端。
// 对标 admin-web/src/api/http.js,但使用 uni.request 而非 axios。
// 约定:
//   - baseURL 见 getBaseUrl() — H5 dev 走 Vite proxy 到后端,App 走完整 URL
//   - 自动注入 Authorization: Bearer <token>
//   - 响应统一解包 R<T>:成功返回 data.data,非 0 code 弹 toast 并 reject
//   - 401 清 token + 跳登录

const API_PREFIX = '/api'

function getBaseUrl() {
  // App:直接打完整后端地址(APK 跑在手机里,没有 CORS 限制)
  // H5 dev:让 vite dev server 代理,和 admin-web 一样的玩法
  // 未来生产 App:改成打包配置里读 env,避免硬编码
  // #ifdef APP-PLUS
  return 'http://www.cmuzi.com:5173' + API_PREFIX
  // #endif
  // #ifdef H5
  return API_PREFIX
  // #endif
  // #ifdef MP-WEIXIN
  // 小程序要 HTTPS 白名单,私有部署没证书先不支持
  return 'http://www.cmuzi.com:5173' + API_PREFIX
  // #endif
}

function toast(msg) {
  uni.showToast({ title: msg || '请求失败', icon: 'none', duration: 2500 })
}

/**
 * 统一请求入口。返回 Promise,resolve 的值是解包后的 data。
 * @param {Object} opts  { url, method='GET', data, header, timeout, skipAuth }
 */
export function request(opts) {
  const url = (opts.url.startsWith('http') ? opts.url : getBaseUrl() + opts.url)
  const header = { 'Content-Type': 'application/json', ...(opts.header || {}) }

  if (!opts.skipAuth) {
    const token = uni.getStorageSync('rms.token')
    if (token) header['Authorization'] = 'Bearer ' + token
  }

  return new Promise((resolve, reject) => {
    uni.request({
      url,
      method: opts.method || 'GET',
      data: opts.data,
      header,
      timeout: opts.timeout || 15000,
      success: (res) => {
        // 网络层 401 → 登出并跳登录
        if (res.statusCode === 401) {
          uni.removeStorageSync('rms.token')
          uni.removeStorageSync('rms.user')
          const pages = getCurrentPages()
          const cur = pages.length ? pages[pages.length - 1].route : ''
          if (cur !== 'pages/login/index') {
            toast(res.data?.msg || '登录已过期,请重新登录')
            uni.reLaunch({ url: '/pages/login/index' })
          }
          return reject(res)
        }

        // 业务 R<T> 解包
        const body = res.data
        if (body && typeof body === 'object' && 'code' in body) {
          if (body.code !== 0) {
            toast(body.msg)
            return reject(body)
          }
          return resolve(body.data)
        }
        // 非 R<T> 结构(如 AI 服务透传),直接返回 body
        return resolve(body)
      },
      fail: (err) => {
        toast(err.errMsg || '网络异常')
        reject(err)
      },
    })
  })
}

export default {
  get: (url, params, opts = {}) => request({ ...opts, url: buildUrlWithParams(url, params), method: 'GET' }),
  post: (url, data, opts = {}) => request({ ...opts, url, data, method: 'POST' }),
  put: (url, data, opts = {}) => request({ ...opts, url, data, method: 'PUT' }),
  del: (url, opts = {}) => request({ ...opts, url, method: 'DELETE' }),
}

function buildUrlWithParams(url, params) {
  if (!params) return url
  const parts = []
  for (const k in params) {
    const v = params[k]
    if (v === undefined || v === null || v === '') continue
    parts.push(`${encodeURIComponent(k)}=${encodeURIComponent(v)}`)
  }
  return parts.length ? `${url}${url.includes('?') ? '&' : '?'}${parts.join('&')}` : url
}
