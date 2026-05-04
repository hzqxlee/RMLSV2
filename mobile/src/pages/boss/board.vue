<template>
  <view class="page">
    <view v-if="!auth.isBoss" class="forbidden">仅老板账号可访问</view>

    <template v-else>
      <!-- 待审批汇总 -->
      <view class="section-title">待审批</view>
      <view class="approval-grid">
        <view class="approval-card" @click="openList('contract-draft')">
          <view class="count">{{ pending.contractDraft }}</view>
          <view class="label">合同草稿</view>
        </view>
        <view class="approval-card" @click="openList('contract-pending')">
          <view class="count">{{ pending.contractApproval }}</view>
          <view class="label">合同审批</view>
        </view>
        <view class="approval-card" @click="openList('purchase-review')">
          <view class="count">{{ pending.purchaseReview }}</view>
          <view class="label">采购审核</view>
        </view>
        <view class="approval-card" @click="openList('purchase-approve')">
          <view class="count">{{ pending.purchaseApproval }}</view>
          <view class="label">采购审批</view>
        </view>
        <view class="approval-card" @click="openList('expense-pending')">
          <view class="count">{{ pending.expensePending }}</view>
          <view class="label">差旅审批</view>
        </view>
      </view>

      <!-- 合同看板 -->
      <view class="section-title">合同 · 财务</view>
      <view class="finance-card">
        <view class="finance-row">
          <text class="lbl">履约中合同</text>
          <text class="val">{{ kpi.activeContracts }} 份</text>
        </view>
        <view class="finance-row">
          <text class="lbl">履约中总额</text>
          <text class="val">¥{{ fmtMoney(kpi.activeAmount) }}</text>
        </view>
        <view class="finance-row">
          <text class="lbl">今年签约额</text>
          <text class="val">¥{{ fmtMoney(kpi.ytdAmount) }}</text>
        </view>
      </view>

      <!-- 快捷操作 -->
      <view class="section-title">快捷</view>
      <view class="quick-row">
        <button class="btn ghost" @click="reload">刷新</button>
        <button class="btn ghost" @click="goIndex">回任务台</button>
      </view>
    </template>
  </view>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import http from '../../api/http'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const pending = reactive({
  contractDraft: 0, contractApproval: 0,
  purchaseReview: 0, purchaseApproval: 0,
  expensePending: 0,
})
const kpi = reactive({ activeContracts: 0, activeAmount: 0, ytdAmount: 0 })

onShow(() => {
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  if (auth.isBoss) reload()
})

async function reload() {
  await Promise.all([loadPending(), loadKpi()])
}

async function loadPending() {
  try {
    const [cd, ca, pr, pa, ex] = await Promise.all([
      http.get('/contracts', { page: 1, size: 1, status: 'DRAFT' }).catch(() => ({ total: 0 })),
      http.get('/contracts', { page: 1, size: 1, status: 'PENDING_APPROVAL' }).catch(() => ({ total: 0 })),
      http.get('/purchase-requests', { page: 1, size: 1, status: 'PENDING_REVIEW' }).catch(() => ({ total: 0 })),
      http.get('/purchase-requests', { page: 1, size: 1, status: 'PENDING_APPROVAL' }).catch(() => ({ total: 0 })),
      http.get('/cost/expense/pending').catch(() => []),
    ])
    pending.contractDraft = Number(cd.total || 0)
    pending.contractApproval = Number(ca.total || 0)
    pending.purchaseReview = Number(pr.total || 0)
    pending.purchaseApproval = Number(pa.total || 0)
    pending.expensePending = Array.isArray(ex) ? ex.length : 0
  } catch (_) {}
}

async function loadKpi() {
  try {
    const d = await http.get('/stats/dashboard').catch(() => null)
    if (d && d.kpi) {
      kpi.activeContracts = d.kpi.activeContractCount || 0
      kpi.activeAmount = d.kpi.activeContractAmount || 0
      kpi.ytdAmount = d.kpi.contractAmountYtd || 0
    }
  } catch (_) {}
}

function fmtMoney(n) {
  return Number(n || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function openList(which) {
  // 映射到审批中心的具体 Tab
  const tab = {
    'contract-draft': 'contract', 'contract-pending': 'contract',
    'purchase-review': 'purchase', 'purchase-approve': 'purchase',
    'expense-pending': 'expense',
  }[which] || 'purchase'
  uni.navigateTo({ url: '/pages/boss/approvals?tab=' + tab })
}

function goIndex() {
  uni.navigateBack({ fail: () => uni.reLaunch({ url: '/pages/index/index' }) })
}
</script>

<style lang="scss">
.page { padding: 24rpx; }
.forbidden {
  padding: 120rpx 0;
  text-align: center;
  color: #909399;
  font-size: 28rpx;
}
.section-title {
  font-size: 26rpx;
  color: #909399;
  margin: 20rpx 8rpx 14rpx;
  letter-spacing: 1rpx;
}
.approval-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16rpx;
  margin-bottom: 24rpx;
}
.approval-card {
  background: #fff;
  border-radius: 10rpx;
  padding: 24rpx 16rpx;
  text-align: center;
}
.approval-card .count {
  font-size: 40rpx;
  font-weight: 700;
  color: #1890ff;
  font-feature-settings: 'tnum';
}
.approval-card .label {
  font-size: 22rpx;
  color: #606266;
  margin-top: 6rpx;
}
.finance-card {
  background: #fff;
  border-radius: 10rpx;
  padding: 24rpx;
}
.finance-row {
  display: flex;
  justify-content: space-between;
  font-size: 28rpx;
  padding: 14rpx 0;
  border-bottom: 1rpx solid #ebeef5;
}
.finance-row:last-child { border-bottom: 0; }
.finance-row .lbl { color: #606266; }
.finance-row .val { color: #1f2d3d; font-weight: 500; font-feature-settings: 'tnum'; }
.quick-row {
  display: flex;
  gap: 16rpx;
  margin-top: 24rpx;
}
.btn {
  flex: 1;
  height: 80rpx;
  font-size: 28rpx;
  border-radius: 8rpx;
  border: 0;
}
.btn.ghost { background: #ecf5ff; color: #409eff; border: 1rpx solid #d9ecff; }
</style>
