<template>
  <view class="page">
    <!-- KPI 卡片 -->
    <view class="kpi-row">
      <view class="kpi-card">
        <text class="kpi-label">本月报销</text>
        <text class="kpi-value">¥{{ fmtMoney(monthTotal) }}</text>
      </view>
      <view class="kpi-card">
        <text class="kpi-label">待审批</text>
        <text class="kpi-value warn">¥{{ fmtMoney(pendingTotal) }}</text>
      </view>
      <view class="kpi-card">
        <text class="kpi-label">已通过</text>
        <text class="kpi-value success">¥{{ fmtMoney(approvedTotal) }}</text>
      </view>
    </view>

    <!-- 状态筛选 -->
    <view class="tabs">
      <text class="tab" :class="{ active: tab === 'ALL' }" @click="tab = 'ALL'">全部</text>
      <text class="tab" :class="{ active: tab === 'PENDING' }" @click="tab = 'PENDING'">待审批</text>
      <text class="tab" :class="{ active: tab === 'APPROVED' }" @click="tab = 'APPROVED'">已通过</text>
      <text class="tab" :class="{ active: tab === 'REJECTED' }" @click="tab = 'REJECTED'">已拒绝</text>
    </view>

    <!-- 列表 -->
    <view v-if="filtered.length === 0" class="empty">暂无报销记录</view>
    <view v-for="item in filtered" :key="item.id" class="expense-card" @click="goDetail(item)">
      <view class="ec-top">
        <text class="ec-type">{{ expenseTypeLabel(item.expenseType) }}</text>
        <text class="ec-amount">¥{{ fmtMoney(item.amount) }}</text>
      </view>
      <view class="ec-bottom">
        <text class="ec-task" v-if="item.taskId">任务 #{{ item.taskId }}</text>
        <text class="ec-date">{{ fmtDate(item.occurredOn || item.createdAt) }}</text>
        <text class="ec-status" :class="'st-' + (item.approvalStatus || '').toLowerCase()">{{ approvalLabel(item.approvalStatus) }}</text>
      </view>
      <view v-if="item.remark" class="ec-remark">{{ item.remark }}</view>
    </view>
  </view>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import http from '../../api/http'

const expenses = ref([])
const tab = ref('ALL')
const loading = ref(false)

const filtered = computed(() => {
  if (tab.value === 'ALL') return expenses.value
  return expenses.value.filter(e => e.approvalStatus === tab.value)
})

const monthTotal = computed(() => {
  const now = new Date()
  const ym = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
  return expenses.value
    .filter(e => (e.occurredOn || e.createdAt || '').startsWith(ym))
    .reduce((s, e) => s + Number(e.amount || 0), 0)
})
const pendingTotal = computed(() => expenses.value.filter(e => e.approvalStatus === 'PENDING').reduce((s, e) => s + Number(e.amount || 0), 0))
const approvedTotal = computed(() => expenses.value.filter(e => e.approvalStatus === 'APPROVED').reduce((s, e) => s + Number(e.amount || 0), 0))

function expenseTypeLabel(s) {
  return ({ TRANSPORT: '交通', MEAL: '餐补', LODGING: '住宿', POSTAGE: '邮寄', TOLL: '高速费', OTHER: '其它' })[s] || s || '—'
}
function approvalLabel(s) {
  return ({ PENDING: '待审批', APPROVED: '已通过', REJECTED: '已拒绝' })[s] || s || '—'
}
function fmtMoney(n) { return Number(n || 0).toFixed(2) }
function fmtDate(d) { return d ? String(d).substring(0, 10) : '' }

function goDetail(item) {
  // 可跳转任务详情查看关联任务
  if (item.taskId) {
    uni.navigateTo({ url: `/pages/task/detail?id=${item.taskId}` })
  }
}

async function load() {
  loading.value = true
  try {
    const data = await http.get('/cost/expense')
    expenses.value = Array.isArray(data) ? data : []
  } catch (_) {} finally { loading.value = false }
}

onMounted(load)
</script>

<style lang="scss">
.page { padding: 24rpx; }

.kpi-row { display: flex; gap: 16rpx; margin-bottom: 20rpx; }
.kpi-card {
  flex: 1; background: #fff; border-radius: 10rpx; padding: 20rpx; text-align: center;
}
.kpi-label { font-size: 22rpx; color: #909399; }
.kpi-value { display: block; font-size: 32rpx; font-weight: 600; color: #1f2d3d; margin-top: 8rpx; font-feature-settings: 'tnum'; }
.kpi-value.warn { color: #e6a23c; }
.kpi-value.success { color: #67c23a; }

.tabs { display: flex; background: #fff; border-radius: 10rpx; margin-bottom: 16rpx; overflow: hidden; }
.tab {
  flex: 1; text-align: center; padding: 20rpx 0; font-size: 26rpx; color: #606266;
  border-bottom: 4rpx solid transparent;
}
.tab.active { color: #1890ff; border-bottom-color: #1890ff; font-weight: 600; }

.empty { text-align: center; color: #909399; font-size: 26rpx; padding: 80rpx 0; }

.expense-card {
  background: #fff; border-radius: 10rpx; padding: 20rpx 24rpx; margin-bottom: 12rpx;
}
.ec-top { display: flex; justify-content: space-between; align-items: center; }
.ec-type { font-size: 28rpx; color: #1f2d3d; font-weight: 500; }
.ec-amount { font-size: 30rpx; font-weight: 600; color: #1f2d3d; font-feature-settings: 'tnum'; }
.ec-bottom { display: flex; gap: 16rpx; margin-top: 8rpx; font-size: 22rpx; color: #909399; }
.ec-status {
  padding: 2rpx 10rpx; border-radius: 4rpx; font-size: 20rpx;
}
.st-pending { background: #fdf6ec; color: #e6a23c; }
.st-approved { background: #f0f9eb; color: #67c23a; }
.st-rejected { background: #fef0f0; color: #f56c6c; }
.ec-remark { font-size: 24rpx; color: #606266; margin-top: 8rpx; }
</style>
