/**
 * GPS 位置上报工具
 * - 前台：每 5 分钟上报一次
 * - 后台：每 30 分钟上报一次
 * - 仅在工程师有进行中任务时上报
 * - GPS 精度 > 100m 时跳过
 */
import http from '../api/http'

const FG_INTERVAL = 5 * 60 * 1000   // 5 分钟
const BG_INTERVAL = 30 * 60 * 1000   // 30 分钟
const ACTIVE_STATUSES = ['EN_ROUTE', 'ONSITE', 'DIAGNOSED', 'REPAIRING']

let timer = null
let currentInterval = FG_INTERVAL
let isRunning = false

async function reportLocation() {
  try {
    // 检查是否有进行中任务（检查最常见的活跃状态）
    let hasActiveTask = false
    for (const status of ACTIVE_STATUSES) {
      const data = await http.get('/tasks', { size: 1, status }).catch(() => null)
      if (data?.list?.length > 0) { hasActiveTask = true; break }
    }
    if (!hasActiveTask) return
    if (!hasActiveTask) return

    // 获取 GPS
    const loc = await new Promise((resolve, reject) => {
      uni.getLocation({
        type: 'gcj02',
        success: resolve,
        fail: reject,
      })
    }).catch(() => null)

    if (!loc) return
    // 精度 > 100m 跳过
    if (loc.accuracy && loc.accuracy > 100) return

    // 上报
    await http.post('/engineers/me/location', {
      lng: loc.longitude,
      lat: loc.latitude,
    }).catch(() => {})
  } catch (_) {
    // 静默失败
  }
}

function startTimer() {
  stopTimer()
  timer = setInterval(reportLocation, currentInterval)
}

function stopTimer() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

export function startLocationReporter() {
  if (isRunning) return
  isRunning = true
  currentInterval = FG_INTERVAL
  // 启动后延迟 30 秒做第一次上报
  setTimeout(reportLocation, 30000)
  startTimer()
}

export function onAppForeground() {
  if (!isRunning) return
  currentInterval = FG_INTERVAL
  startTimer()
  // 回到前台立即上报一次
  reportLocation()
}

export function onAppBackground() {
  if (!isRunning) return
  currentInterval = BG_INTERVAL
  startTimer()
}

export function stopLocationReporter() {
  isRunning = false
  stopTimer()
}
