<template>
  <view class="page">
    <view v-if="!auth.isBoss" class="forbidden">仅老板账号可访问</view>

    <template v-else>
      <!-- Tab 切换 -->
      <view class="tabs">
        <view
          v-for="t in tabs"
          :key="t.key"
          class="tab"
          :class="{ active: activeTab === t.key }"
          @click="switchTab(t.key)"
        >
          {{ t.label }}
          <text v-if="counts[t.key] > 0" class="count">{{ counts[t.key] }}</text>
        </view>
      </view>

      <!-- 采购:待审核 + 待审批 都列出来 -->
      <view v-if="activeTab === 'purchase'">
        <view v-if="loading" class="empty">加载中…</view>
        <view v-else-if="purchaseList.length === 0" class="empty">暂无待处理</view>
        <view v-else>
          <view v-for="p in purchaseList" :key="p.id" class="card">
            <view class="card-head">
              <text class="req-no">{{ p.requestNo }}</text>
              <text class="status" :class="'status-' + p.status.toLowerCase()">
                {{ p.status === 'PENDING_REVIEW' ? '待审核' : '待审批' }}
              </text>
            </view>
            <view class="card-title">{{ p.reason || '—' }}</view>
            <view class="card-meta">
              <text>申请人:{{ p.applicantName || '—' }}</text>
              <text>金额:¥{{ fmtMoney(p.totalEstimated) }}</text>
            </view>
            <view class="card-meta">
              <text v-if="p.priority === 'URGENT'" class="prio-urgent">紧急</text>
              <text>提交:{{ fmtTime(p.createdAt) }}</text>
            </view>
            <view class="card-actions">
              <button class="btn success" size="mini" @click="actPurchase(p, p.status === 'PENDING_REVIEW' ? 'review' : 'approve')">
                {{ p.status === 'PENDING_REVIEW' ? '审核通过' : '批准' }}
              </button>
              <button class="btn danger" size="mini" @click="rejectPurchase(p)">驳回</button>
            </view>
          </view>
        </view>
      </view>

      <!-- 合同 -->
      <view v-if="activeTab === 'contract'">
        <view v-if="loading" class="empty">加载中…</view>
        <view v-else-if="contractList.length === 0" class="empty">暂无待处理</view>
        <view v-else>
          <view v-for="c in contractList" :key="c.id" class="card">
            <view class="card-head">
              <text class="req-no">{{ c.contractNo }}</text>
              <text class="status" :class="'status-' + c.status.toLowerCase()">
                {{ c.status === 'DRAFT' ? '草稿' : '待审批' }}
              </text>
            </view>
            <view class="card-title">{{ contractTypeLabel(c.contractType) }} · {{ c.customerName || '客户 #' + c.customerId }}</view>
            <view class="card-meta">
              <text>金额:¥{{ fmtMoney(c.amount) }}</text>
              <text v-if="c.startDate">起止:{{ c.startDate }} ~ {{ c.endDate || '—' }}</text>
            </view>
            <view class="card-actions">
              <button class="btn success" size="mini" @click="approveContract(c)">批准</button>
              <button class="btn danger" size="mini" @click="rejectContract(c)">驳回</button>
            </view>
          </view>
        </view>
      </view>

      <!-- 差旅/费用 -->
      <view v-if="activeTab === 'expense'">
        <view v-if="loading" class="empty">加载中…</view>
        <view v-else-if="expenseList.length === 0" class="empty">暂无待处理</view>
        <view v-else>
          <view v-for="e in expenseList" :key="e.id" class="card">
            <view class="card-head">
              <text class="req-no">费用 #{{ e.id }}</text>
              <text class="status status-pending_approval">待审批</text>
            </view>
            <view class="card-title">{{ expenseTypeLabel(e.expenseType) }} · {{ e.engineerName || '工程师' }}</view>
            <view class="card-meta">
              <text>金额:¥{{ fmtMoney(e.amount) }}</text>
              <text>日期:{{ e.occurredOn || '—' }}</text>
            </view>
            <view v-if="e.remark" class="card-meta remark">{{ e.remark }}</view>
            <view class="card-actions">
              <button class="btn success" size="mini" @click="approveExpense(e)">批准</button>
              <button class="btn danger" size="mini" @click="rejectExpense(e)">驳回</button>
            </view>
          </view>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import http from '../../api/http'
import { useAuthStore } from '../../stores/auth'
import { contractTypeLabel } from '../../constants/status'

const auth = useAuthStore()
const loading = ref(false)
const activeTab = ref('purchase')

const tabs = [
  { key: 'purchase', label: '采购' },
  { key: 'contract', label: '合同' },
  { key: 'expense', label: '差旅' },
]
const counts = reactive({ purchase: 0, contract: 0, expense: 0 })

const purchaseList = ref([])
const contractList = ref([])
const expenseList = ref([])

onLoad((query) => {
  if (query?.tab && ['purchase', 'contract', 'expense'].includes(query.tab)) {
    activeTab.value = query.tab
  }
})
onShow(() => {
  if (!auth.isLoggedIn) return uni.reLaunch({ url: '/pages/login/index' })
  if (!auth.isBoss) return
  loadCounts()
  load(activeTab.value)
})

function switchTab(key) {
  activeTab.value = key
  load(key)
}

async function load(key) {
  loading.value = true
  try {
    if (key === 'purchase') {
      const [r1, r2] = await Promise.all([
        http.get('/purchase-requests', { page: 1, size: 50, status: 'PENDING_REVIEW' }),
        http.get('/purchase-requests', { page: 1, size: 50, status: 'PENDING_APPROVAL' }),
      ])
      purchaseList.value = [...(r1.list || []), ...(r2.list || [])]
    } else if (key === 'contract') {
      const [r1, r2] = await Promise.all([
        http.get('/contracts', { page: 1, size: 50, status: 'DRAFT' }),
        http.get('/contracts', { page: 1, size: 50, status: 'PENDING_APPROVAL' }),
      ])
      contractList.value = [...(r1.list || []), ...(r2.list || [])]
    } else if (key === 'expense') {
      expenseList.value = await http.get('/cost/expense/pending')
    }
  } finally { loading.value = false }
}

async function loadCounts() {
  const [r1, r2, c1, c2, exp] = await Promise.all([
    http.get('/purchase-requests', { page: 1, size: 1, status: 'PENDING_REVIEW' }).catch(() => ({ total: 0 })),
    http.get('/purchase-requests', { page: 1, size: 1, status: 'PENDING_APPROVAL' }).catch(() => ({ total: 0 })),
    http.get('/contracts', { page: 1, size: 1, status: 'DRAFT' }).catch(() => ({ total: 0 })),
    http.get('/contracts', { page: 1, size: 1, status: 'PENDING_APPROVAL' }).catch(() => ({ total: 0 })),
    http.get('/cost/expense/pending').catch(() => []),
  ])
  counts.purchase = Number(r1.total || 0) + Number(r2.total || 0)
  counts.contract = Number(c1.total || 0) + Number(c2.total || 0)
  counts.expense = Array.isArray(exp) ? exp.length : 0
}

function fmtTime(iso) { return iso ? String(iso).replace('T', ' ').substring(5, 16) : '' }
function fmtMoney(n) { return Number(n || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) }
function expenseTypeLabel(t) {
  return ({ TRANSPORT: '交通', MEAL: '餐补', LODGING: '住宿', POSTAGE: '邮寄', OTHER: '其它' })[t] || t || '—'
}

// --- 采购审批 ---
async function actPurchase(p, action) {
  const label = action === 'review' ? '审核通过' : '批准'
  const ok = await confirm(`确定${label} ${p.requestNo}?`)
  if (!ok) return
  try {
    await http.post(`/purchase-requests/${p.id}/${action}`, { comment: '移动端' + label })
    uni.showToast({ title: label + '成功', icon: 'success' })
    await refresh()
  } catch (_) {}
}
async function rejectPurchase(p) {
  const reason = await prompt(`驳回 ${p.requestNo}`, '请输入驳回原因')
  if (!reason) return
  try {
    await http.post(`/purchase-requests/${p.id}/reject`, { reason })
    uni.showToast({ title: '已驳回', icon: 'success' })
    await refresh()
  } catch (_) {}
}

// --- 合同审批 ---
async function approveContract(c) {
  const ok = await confirm(`确定批准 ${c.contractNo}?`)
  if (!ok) return
  try {
    await http.post(`/contracts/${c.id}/approve`, { comment: '移动端批准' })
    uni.showToast({ title: '批准成功', icon: 'success' })
    await refresh()
  } catch (_) {}
}
async function rejectContract(c) {
  const reason = await prompt(`驳回 ${c.contractNo}`, '请输入驳回原因')
  if (!reason) return
  try {
    await http.post(`/contracts/${c.id}/reject`, { reason })
    uni.showToast({ title: '已驳回', icon: 'success' })
    await refresh()
  } catch (_) {}
}

// --- 费用审批 ---
async function approveExpense(e) {
  const ok = await confirm(`批准 ¥${fmtMoney(e.amount)} 的${expenseTypeLabel(e.expenseType)}费用?`)
  if (!ok) return
  try {
    await http.post(`/cost/expense/${e.id}/approve`)
    uni.showToast({ title: '已批准', icon: 'success' })
    await refresh()
  } catch (_) {}
}
async function rejectExpense(e) {
  const reason = await prompt(`驳回费用 #${e.id}`, '请输入驳回原因')
  if (!reason) return
  try {
    await http.post(`/cost/expense/${e.id}/reject`, { reason })
    uni.showToast({ title: '已驳回', icon: 'success' })
    await refresh()
  } catch (_) {}
}

async function refresh() {
  await Promise.all([load(activeTab.value), loadCounts()])
}

function confirm(content) {
  return new Promise((resolve) => {
    uni.showModal({
      title: '确认',
      content,
      success: (r) => resolve(!!r.confirm),
      fail: () => resolve(false),
    })
  })
}
function prompt(title, placeholder) {
  return new Promise((resolve) => {
    uni.showModal({
      title,
      editable: true,
      placeholderText: placeholder,
      success: (r) => resolve(r.confirm ? (r.content || '').trim() : null),
      fail: () => resolve(null),
    })
  })
}
</script>

<style lang="scss">
.page { padding-bottom: 40rpx; }
.forbidden { padding: 120rpx 0; text-align: center; color: #909399; }

.tabs {
  display: flex;
  background: #fff;
  border-bottom: 1rpx solid #ebeef5;
  position: sticky;
  top: 0;
  z-index: 10;
}
.tab {
  flex: 1;
  text-align: center;
  padding: 24rpx 0;
  font-size: 28rpx;
  color: #606266;
  position: relative;
}
.tab.active {
  color: #1890ff;
  font-weight: 600;
}
.tab.active::after {
  content: '';
  position: absolute;
  bottom: 0;
  left: 20%;
  right: 20%;
  height: 4rpx;
  background: #1890ff;
}
.tab .count {
  display: inline-block;
  min-width: 32rpx;
  height: 32rpx;
  line-height: 32rpx;
  padding: 0 8rpx;
  margin-left: 6rpx;
  background: #f56c6c;
  color: #fff;
  font-size: 20rpx;
  border-radius: 16rpx;
  vertical-align: middle;
}

.card {
  background: #fff;
  margin: 16rpx;
  padding: 24rpx;
  border-radius: 10rpx;
  box-shadow: 0 1rpx 4rpx rgba(0,0,0,0.04);
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12rpx;
}
.req-no {
  font-size: 26rpx;
  color: #409eff;
  font-weight: 500;
  font-feature-settings: 'tnum';
}
.status {
  font-size: 22rpx;
  padding: 4rpx 12rpx;
  border-radius: 4rpx;
}
.status-pending_review, .status-draft { background: #fdf6ec; color: #e6a23c; }
.status-pending_approval { background: #ecf5ff; color: #409eff; }

.card-title {
  font-size: 28rpx;
  color: #1f2d3d;
  font-weight: 500;
  margin-bottom: 12rpx;
  line-height: 1.5;
}
.card-meta {
  font-size: 24rpx;
  color: #606266;
  margin-top: 6rpx;
  display: flex;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12rpx;
}
.card-meta .prio-urgent {
  background: #fef0f0; color: #f56c6c;
  padding: 2rpx 10rpx; border-radius: 4rpx; font-size: 22rpx;
}
.card-meta.remark {
  color: #909399;
  font-size: 22rpx;
  font-style: italic;
}
.card-actions {
  display: flex;
  gap: 16rpx;
  margin-top: 20rpx;
  padding-top: 16rpx;
  border-top: 1rpx solid #ebeef5;
}
.btn {
  flex: 1;
  height: 64rpx;
  line-height: 64rpx;
  font-size: 26rpx;
  border-radius: 6rpx;
  border: 0;
}
.btn.success { background: #1890ff; color: #fff; }
.btn.danger { background: #fff; color: #f56c6c; border: 1rpx solid #f56c6c; }

.empty {
  text-align: center;
  color: #909399;
  padding: 80rpx 0;
  font-size: 26rpx;
}
</style>
