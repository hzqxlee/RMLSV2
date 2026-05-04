<template>
  <view class="page" v-if="auth.isLoggedIn">
    <!-- 顶部栏:用户 + 角色 + 老板台入口 -->
    <view class="topbar">
      <view class="topbar-left">
        <view class="user-name">{{ auth.displayName }}</view>
        <view class="user-role">{{ auth.roleLabel }}</view>
      </view>
      <view class="topbar-right">
        <view v-if="auth.isBoss" class="boss-entry" @click="goBoss">
          <text>老板台</text>
          <text v-if="bossBadge > 0" class="badge">{{ bossBadge > 99 ? '99+' : bossBadge }}</text>
        </view>
        <view class="profile-entry" @click="goProfile">我的</view>
      </view>
    </view>

    <!-- KPI 条 -->
    <view class="kpi-row">
      <view class="kpi-item">
        <view class="kpi-value">{{ kpi.openCount || 0 }}</view>
        <view class="kpi-label">未完结</view>
      </view>
      <view class="kpi-item">
        <view class="kpi-value">{{ kpi.onsiteCount || 0 }}</view>
        <view class="kpi-label">进行中</view>
      </view>
      <view class="kpi-item">
        <view class="kpi-value">{{ kpi.doneCount || 0 }}</view>
        <view class="kpi-label">本周完工</view>
      </view>
    </view>

    <!-- 搜索框 -->
    <view class="search-bar">
      <input
        class="search-input"
        v-model="keyword"
        placeholder="搜索任务号 / 客户 / 故障关键字"
        @confirm="doSearch"
      />
      <text v-if="keyword" class="search-clear" @click="clearSearch">✕</text>
    </view>

    <!-- 快捷动作 -->
    <view class="quick-actions">
      <view class="qa-btn" @click="scanArrival">
        <text class="qa-icon">📱</text>
        <text>扫码到场</text>
      </view>
    </view>

    <!-- 状态筛选 -->
    <scroll-view class="status-tabs" scroll-x>
      <view
        v-for="s in statusOptions"
        :key="s.key"
        class="status-tab"
        :class="{ active: filterStatus === s.key }"
        @click="switchStatus(s.key)"
      >
        {{ s.label }}
      </view>
    </scroll-view>

    <!-- 任务列表 -->
    <view v-if="loading && tasks.length === 0" class="task-list">
      <!-- 加载骨架 -->
      <view v-for="n in 3" :key="n" class="task-card skeleton">
        <view class="sk-bar sk-w-40"></view>
        <view class="sk-bar sk-w-70"></view>
        <view class="sk-bar sk-w-90"></view>
      </view>
    </view>
    <view v-else-if="filteredTasks.length === 0" class="empty">暂无任务</view>
    <view v-else class="task-list">
      <view
        v-for="t in filteredTasks"
        :key="t.id"
        class="task-card"
        @click="openTask(t)"
      >
        <view class="task-head">
          <text class="task-no">{{ t.taskNo }}</text>
          <text class="task-tag" :class="'tag-' + tagTypeOf(t.status)">
            {{ taskStatusLabel(t.status) }}
          </text>
        </view>
        <view class="task-title">
          {{ taskTypeLabel(t.taskType) }} · {{ t.customerName || '—' }}
        </view>
        <view class="task-fault">{{ t.faultDesc || '—' }}</view>
        <view class="task-foot">
          <text v-if="t.priority === 'URGENT'" class="prio urgent">紧急</text>
          <text v-else-if="t.priority === 'CRITICAL'" class="prio critical">重大</text>
          <text v-else class="prio normal">普通</text>
          <text class="deadline" v-if="t.slaArriveDeadline">到场截止:{{ fmtTime(t.slaArriveDeadline) }}</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import http from '../../api/http'
import { useAuthStore } from '../../stores/auth'
import { taskStatusLabel, taskTypeLabel } from '../../constants/status'

const auth = useAuthStore()
const loading = ref(false)
const tasks = ref([])
const kpi = reactive({ openCount: 0, onsiteCount: 0, doneCount: 0 })
const filterStatus = ref('ALL')
const bossBadge = ref(0)
const keyword = ref('')

const statusOptions = [
  { key: 'ALL', label: '全部' },
  { key: 'NEW', label: '待派工' },
  { key: 'DISPATCHED', label: '已派' },
  { key: 'ONSITE', label: '进行中' },
  { key: 'DIAGNOSED', label: '已诊断' },
  { key: 'REPAIRING', label: '维修中' },
  { key: 'DONE', label: '完工' },
  { key: 'VERIFIED', label: '已验收' },
]

const filteredTasks = computed(() => {
  let list = tasks.value
  // 关键字本地过滤(比再发请求省事)
  const kw = keyword.value?.trim()
  if (kw) {
    const low = kw.toLowerCase()
    list = list.filter(t =>
      (t.taskNo || '').toLowerCase().includes(low)
      || (t.customerName || '').toLowerCase().includes(low)
      || (t.faultDesc || '').toLowerCase().includes(low)
    )
  }
  if (filterStatus.value === 'ALL') return list
  if (filterStatus.value === 'ONSITE') {
    return list.filter(t => ['ONSITE', 'DIAGNOSED', 'REPAIRING'].includes(t.status))
  }
  return list.filter(t => t.status === filterStatus.value)
})

function doSearch() { /* keyword 是响应式,computed 会自动重算 */ }
function clearSearch() { keyword.value = '' }

function tagTypeOf(s) {
  return ({
    NEW: 'warn', DISPATCHED: 'warn',
    ONSITE: 'primary', DIAGNOSED: 'primary', REPAIRING: 'primary',
    DONE: 'success', VERIFIED: 'success', CLOSED: 'info',
    CANCELLED: 'danger',
  })[s] || ''
}

function fmtTime(iso) {
  if (!iso) return ''
  return String(iso).replace('T', ' ').substring(5, 16)
}

function switchStatus(key) {
  filterStatus.value = key
}

function openTask(t) {
  uni.navigateTo({ url: '/pages/task/detail?id=' + t.id })
}

function scanArrival() {
  uni.scanCode({
    scanType: ['qrCode', 'barCode'],
    success: async (res) => {
      const code = (res.result || '').trim()
      if (!code) return
      uni.showLoading({ title: '查找中…' })
      try {
        // 约定:QR 内容为仪器编号(serialNo),或直接 "rms://instrument/{id}" / "rms://task/{id}"
        let matched = null
        if (code.startsWith('rms://task/')) {
          const tid = code.replace('rms://task/', '')
          uni.hideLoading()
          uni.navigateTo({ url: '/pages/task/detail?id=' + tid })
          return
        }
        let instrumentId = null
        if (code.startsWith('rms://instrument/')) {
          instrumentId = code.replace('rms://instrument/', '')
        } else {
          // 按 serialNo 查仪器
          const r = await http.get('/instruments', { keyword: code, page: 1, size: 5 }).catch(() => ({ list: [] }))
          if (r.list?.length === 1) instrumentId = r.list[0].id
          else if (r.list?.length > 1) {
            uni.hideLoading()
            uni.showToast({ title: '匹配到多台仪器,请手动搜索', icon: 'none' })
            return
          }
        }
        if (!instrumentId) {
          uni.hideLoading()
          uni.showToast({ title: '未找到匹配仪器:' + code.slice(0, 20), icon: 'none' })
          return
        }
        // 找这台仪器上我的进行中任务
        matched = tasks.value.find(t => t.instrumentId === Number(instrumentId)
          && ['DISPATCHED', 'ONSITE', 'DIAGNOSED', 'REPAIRING'].includes(t.status))
        uni.hideLoading()
        if (matched) {
          if (matched.status === 'DISPATCHED') {
            // 直接推进到 ONSITE
            try {
              await http.post(`/tasks/${matched.id}/transition`, { toStatus: 'ONSITE' })
              uni.showToast({ title: '已到场', icon: 'success' })
            } catch (_) {}
          }
          uni.navigateTo({ url: '/pages/task/detail?id=' + matched.id })
        } else {
          uni.showToast({ title: '此仪器没有我的待处理任务', icon: 'none' })
        }
      } catch (_) {
        uni.hideLoading()
      }
    },
    fail: (err) => {
      if (err.errMsg && !err.errMsg.includes('cancel')) {
        uni.showToast({ title: '扫码不可用(H5 浏览器需 Chrome/Android)', icon: 'none' })
      }
    },
  })
}

function goBoss() {
  uni.navigateTo({ url: '/pages/boss/board' })
}
function goProfile() {
  uni.navigateTo({ url: '/pages/profile/index' })
}

async function loadTasks() {
  loading.value = true
  try {
    // 工程师看自己的任务;老板 + 后勤看全部
    const params = { page: 1, size: 100 }
    if (auth.isEngineer && !auth.isBoss && !auth.isStaff) {
      // 后端 /stats/me 会按当前 JWT 用户过滤
    }
    const d = await http.get('/tasks', params)
    tasks.value = d.list || []
  } finally {
    loading.value = false
  }
}

async function loadKpi() {
  try {
    if (auth.isEngineer && !auth.isBoss) {
      const d = await http.get('/stats/me')
      kpi.openCount = d.kpi?.openCount || 0
      kpi.onsiteCount = d.kpi?.onsiteCount || 0
      kpi.doneCount = d.kpi?.doneCount || 0
    } else {
      // 老板/后勤:从任务列表算
      const open = tasks.value.filter(t => !['DONE', 'VERIFIED', 'CLOSED', 'CANCELLED'].includes(t.status)).length
      const onsite = tasks.value.filter(t => ['ONSITE', 'DIAGNOSED', 'REPAIRING'].includes(t.status)).length
      const done = tasks.value.filter(t => ['DONE', 'VERIFIED'].includes(t.status)).length
      kpi.openCount = open; kpi.onsiteCount = onsite; kpi.doneCount = done
    }
  } catch (_) {}
}

async function loadBossBadge() {
  if (!auth.isBoss) return
  try {
    const [c1, c2, p1, p2, exp] = await Promise.all([
      http.get('/contracts', { page: 1, size: 1, status: 'DRAFT' }).catch(() => ({ total: 0 })),
      http.get('/contracts', { page: 1, size: 1, status: 'PENDING_APPROVAL' }).catch(() => ({ total: 0 })),
      http.get('/purchase-requests', { page: 1, size: 1, status: 'PENDING_REVIEW' }).catch(() => ({ total: 0 })),
      http.get('/purchase-requests', { page: 1, size: 1, status: 'PENDING_APPROVAL' }).catch(() => ({ total: 0 })),
      http.get('/cost/expense/pending').catch(() => []),
    ])
    bossBadge.value = Number(c1.total || 0) + Number(c2.total || 0)
      + Number(p1.total || 0) + Number(p2.total || 0)
      + (Array.isArray(exp) ? exp.length : 0)
  } catch (_) {}
}

// 退出登录移到个人中心(/pages/profile/index)

// uni-app 页面生命周期 onShow:每次回到页面都触发,用来刷新数据。
// Vue 3 <script setup> 下需要从 @dcloudio/uni-app 导入钩子函数调用。
onShow(() => {
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  loadTasks().then(loadKpi)
  loadBossBadge()
})

// 下拉刷新
onPullDownRefresh(async () => {
  await Promise.all([loadTasks(), loadBossBadge()])
  await loadKpi()
  uni.stopPullDownRefresh()
})
</script>

<style lang="scss">
.page {
  padding-bottom: 40rpx;
}
.topbar {
  background: #001529;
  padding: 24rpx 32rpx;
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: #fff;
}
.topbar-left .user-name { font-size: 30rpx; font-weight: 500; }
.topbar-left .user-role { font-size: 22rpx; color: #8fb3e0; margin-top: 4rpx; }
.topbar-right { display: flex; align-items: center; gap: 20rpx; }
.boss-entry {
  position: relative;
  padding: 10rpx 20rpx;
  background: #1890ff;
  border-radius: 6rpx;
  font-size: 24rpx;
}
.boss-entry .badge {
  position: absolute;
  top: -10rpx;
  right: -10rpx;
  min-width: 32rpx;
  height: 32rpx;
  padding: 0 6rpx;
  background: #f56c6c;
  color: #fff;
  border-radius: 16rpx;
  font-size: 20rpx;
  line-height: 32rpx;
  text-align: center;
  box-sizing: border-box;
}
.profile-entry {
  padding: 10rpx 20rpx;
  background: rgba(255, 255, 255, 0.15);
  border-radius: 6rpx;
  font-size: 24rpx;
  color: #fff;
}
.kpi-row {
  display: flex;
  background: #fff;
  padding: 30rpx 20rpx;
  margin-bottom: 16rpx;
  border-bottom: 1rpx solid #ebeef5;
}
.kpi-item {
  flex: 1;
  text-align: center;
}
.kpi-value {
  font-size: 44rpx;
  font-weight: 700;
  color: #1f2d3d;
  font-feature-settings: 'tnum';
}
.kpi-label {
  font-size: 22rpx;
  color: #909399;
  margin-top: 6rpx;
}
.quick-actions {
  display: flex;
  gap: 16rpx;
  padding: 16rpx;
  background: #fff;
  border-bottom: 1rpx solid #ebeef5;
}
.qa-btn {
  flex: 1;
  background: linear-gradient(135deg, #1890ff, #409eff);
  color: #fff;
  padding: 20rpx;
  border-radius: 10rpx;
  text-align: center;
  font-size: 28rpx;
}
.qa-btn .qa-icon {
  display: block;
  font-size: 40rpx;
  margin-bottom: 6rpx;
}
.status-tabs {
  white-space: nowrap;
  background: #fff;
  padding: 16rpx 20rpx;
  border-bottom: 1rpx solid #ebeef5;
}
.status-tab {
  display: inline-block;
  padding: 10rpx 24rpx;
  margin-right: 12rpx;
  background: #f5f7fa;
  color: #606266;
  font-size: 26rpx;
  border-radius: 28rpx;
}
.status-tab.active {
  background: #1890ff;
  color: #fff;
}
.task-list { padding: 16rpx; }
.task-card {
  background: #fff;
  border-radius: 10rpx;
  padding: 24rpx;
  margin-bottom: 16rpx;
  box-shadow: 0 1rpx 4rpx rgba(0,0,0,0.04);
}
.task-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12rpx;
}
.task-no {
  font-size: 26rpx;
  color: #409eff;
  font-weight: 500;
  font-feature-settings: 'tnum';
}
.task-tag {
  font-size: 22rpx;
  padding: 4rpx 12rpx;
  border-radius: 4rpx;
}
.tag-warn { background: #fdf6ec; color: #e6a23c; }
.tag-primary { background: #ecf5ff; color: #409eff; }
.tag-success { background: #f0f9eb; color: #67c23a; }
.tag-info { background: #f4f4f5; color: #909399; }
.tag-danger { background: #fef0f0; color: #f56c6c; }
.task-title {
  font-size: 28rpx;
  color: #1f2d3d;
  font-weight: 500;
  margin-bottom: 8rpx;
}
.task-fault {
  font-size: 24rpx;
  color: #606266;
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.task-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 12rpx;
  font-size: 22rpx;
}
.prio {
  padding: 2rpx 12rpx;
  border-radius: 4rpx;
}
.prio.urgent { background: #fef0f0; color: #f56c6c; }
.prio.critical { background: #f56c6c; color: #fff; }
.prio.normal { background: #f4f4f5; color: #909399; }
.deadline { color: #909399; }
.empty {
  text-align: center;
  color: #909399;
  font-size: 26rpx;
  padding: 100rpx 0;
}

.search-bar {
  position: relative;
  background: #fff;
  padding: 16rpx;
}
.search-input {
  width: 100%;
  height: 72rpx;
  padding: 0 60rpx 0 28rpx;
  background: #f5f7fa;
  border-radius: 36rpx;
  font-size: 26rpx;
  box-sizing: border-box;
}
.search-clear {
  position: absolute;
  right: 36rpx;
  top: 34rpx;
  color: #c0c4cc;
  font-size: 28rpx;
  padding: 8rpx;
}

/* 骨架屏 */
.task-card.skeleton { pointer-events: none; }
.sk-bar {
  height: 24rpx;
  background: linear-gradient(90deg, #f2f2f2 25%, #e6e6e6 50%, #f2f2f2 75%);
  background-size: 200% 100%;
  border-radius: 4rpx;
  margin-bottom: 14rpx;
  animation: sk 1.5s infinite;
}
.sk-w-40 { width: 40%; }
.sk-w-70 { width: 70%; }
.sk-w-90 { width: 90%; }
@keyframes sk {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}
</style>
