<template>
  <view class="page" v-if="auth.isLoggedIn">
    <!-- KPI 条 -->
    <view class="kpi-row">
      <view class="kpi-item">
        <view class="kpi-value" style="color:#fa8c16">{{ kpiPending }}</view>
        <view class="kpi-label">待执行</view>
      </view>
      <view class="kpi-item">
        <view class="kpi-value" style="color:#1890ff">{{ kpiScheduled }}</view>
        <view class="kpi-label">已排程</view>
      </view>
      <view class="kpi-item">
        <view class="kpi-value" style="color:#52c41a">{{ kpiDone }}</view>
        <view class="kpi-label">已完成</view>
      </view>
      <view class="kpi-item">
        <view class="kpi-value" style="color:#f5222d">{{ kpiOverdue }}</view>
        <view class="kpi-label">逾期</view>
      </view>
    </view>

    <!-- 按周分组的计划列表 -->
    <view v-if="loading" class="loading-box">
      <text>加载中...</text>
    </view>
    <view v-else-if="groupedPlans.length === 0" class="empty-box">
      <text>暂无计划</text>
    </view>
    <view v-else>
      <view v-for="group in groupedPlans" :key="group.weekLabel" class="week-group">
        <view class="week-header">
          <text class="week-label">{{ group.weekLabel }}</text>
          <text class="week-count">{{ group.plans.length }} 条</text>
        </view>
        <view v-for="p in group.plans" :key="p.id"
              :class="['plan-card', isOverdue(p) && 'overdue']"
              @click="onPlanClick(p)">
          <view class="plan-top">
            <view :class="['plan-type-tag', p.planType === 'PM' ? 'pm' : 'insp']">
              {{ p.planType === 'PM' ? 'PM' : '巡检' }}
            </view>
            <view :class="['plan-status-tag', 'status-' + p.status.toLowerCase()]">
              {{ statusLabel(p.status) }}
            </view>
          </view>
          <view class="plan-date">{{ p.plannedDate }}</view>
          <view class="plan-customer">{{ p.customerName || '-' }}</view>
          <view class="plan-instrument">{{ p.instrumentLabel || '-' }}</view>
          <view v-if="p.scheduledEngineerName" class="plan-engineer">
            <text class="engineer-icon">&#x1f468;&#x200d;&#x1f527;</text>
            <text>{{ p.scheduledEngineerName }}</text>
          </view>
          <view v-if="p.taskNo" class="plan-task">
            <text class="task-tag">任务</text>
            <text>{{ p.taskNo }}</text>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { useAuthStore } from '../../stores/auth'
import http from '../../api/http'
import { planStatusLabel } from '../../constants/status'

const auth = useAuthStore()
const plans = ref([])
const loading = ref(false)

const statusLabel = s => planStatusLabel(s) || s

const kpiPending = computed(() => plans.value.filter(p => p.status === 'PENDING').length)
const kpiScheduled = computed(() => plans.value.filter(p => p.status === 'SCHEDULED').length)
const kpiDone = computed(() => plans.value.filter(p => p.status === 'DONE').length)
const kpiOverdue = computed(() => {
  const today = new Date().toISOString().slice(0, 10)
  return plans.value.filter(p => p.plannedDate < today && p.status === 'PENDING').length
})

const isOverdue = (p) => {
  const today = new Date().toISOString().slice(0, 10)
  return p.plannedDate < today && p.status === 'PENDING'
}

// Group plans by week
const groupedPlans = computed(() => {
  const groups = []
  let currentWeek = null
  let currentGroup = null

  for (const p of plans.value) {
    const d = new Date(p.plannedDate)
    const weekStart = getWeekStart(d)
    const weekKey = weekStart.toISOString().slice(0, 10)

    if (weekKey !== currentWeek) {
      currentWeek = weekKey
      const weekEnd = new Date(weekStart)
      weekEnd.setDate(weekEnd.getDate() + 6)
      currentGroup = {
        weekLabel: `${weekStart.getMonth()+1}/${weekStart.getDate()} - ${weekEnd.getMonth()+1}/${weekEnd.getDate()}`,
        plans: []
      }
      groups.push(currentGroup)
    }
    currentGroup.plans.push(p)
  }
  return groups
})

function getWeekStart(date) {
  const d = new Date(date)
  const day = d.getDay()
  const diff = d.getDate() - day + (day === 0 ? -6 : 1)
  return new Date(d.setDate(diff))
}

const load = async () => {
  loading.value = true
  try {
    const data = await http.get('/service-plans/my-upcoming', { days: 30 })
    plans.value = data || []
  } catch (e) {
    console.error('Load plans failed:', e)
    plans.value = []
  } finally {
    loading.value = false
  }
}

const onPlanClick = (p) => {
  if (p.status === 'SCHEDULED' && p.taskId) {
    uni.navigateTo({ url: `/pages/task/detail?id=${p.taskId}` })
  } else if (p.status === 'PENDING') {
    uni.showActionSheet({
      itemList: ['生成任务', '跳过'],
      success: (res) => {
        if (res.tapIndex === 0) {
          generateTask(p)
        } else if (res.tapIndex === 1) {
          skipPlan(p)
        }
      }
    })
  }
}

const generateTask = async (p) => {
  try {
    const res = await http.post(`/service-plans/${p.id}/generate-task`)
    uni.showToast({ title: `任务 #${res.taskId} 已生成`, icon: 'success' })
    load()
  } catch (e) {
    uni.showToast({ title: '生成失败', icon: 'none' })
  }
}

const skipPlan = async (p) => {
  uni.showModal({
    title: '跳过计划',
    content: '请输入跳过原因',
    editable: true,
    success: async (res) => {
      if (res.confirm) {
        try {
          await http.post(`/service-plans/${p.id}/skip`, { reason: res.content || '未填写' })
          uni.showToast({ title: '已跳过', icon: 'success' })
          load()
        } catch (e) {
          uni.showToast({ title: '操作失败', icon: 'none' })
        }
      }
    }
  })
}

onShow(() => {
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  load()
})

onPullDownRefresh(() => {
  load().finally(() => uni.stopPullDownRefresh())
})

onMounted(() => {
  if (auth.isLoggedIn) load()
})
</script>

<style scoped>
.page { background: #f5f7fa; min-height: 100vh; padding: 20rpx; }
.kpi-row { display: flex; gap: 16rpx; margin-bottom: 24rpx; }
.kpi-item { flex: 1; background: #fff; border-radius: 12rpx; padding: 20rpx 16rpx; text-align: center; }
.kpi-value { font-size: 40rpx; font-weight: 700; font-variant-numeric: tabular-nums; }
.kpi-label { font-size: 22rpx; color: #999; margin-top: 4rpx; }
.loading-box, .empty-box { text-align: center; padding: 80rpx 0; color: #999; }
.week-group { margin-bottom: 24rpx; }
.week-header { display: flex; justify-content: space-between; align-items: center; padding: 12rpx 4rpx; }
.week-label { font-size: 28rpx; font-weight: 600; color: #333; }
.week-count { font-size: 22rpx; color: #999; }
.plan-card { background: #fff; border-radius: 12rpx; padding: 24rpx; margin-bottom: 16rpx; border-left: 6rpx solid #1890ff; }
.plan-card.overdue { border-left-color: #f5222d; background: #fff2f0; }
.plan-top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12rpx; }
.plan-type-tag { font-size: 22rpx; padding: 4rpx 12rpx; border-radius: 6rpx; }
.plan-type-tag.insp { background: #e6f7ff; color: #1890ff; }
.plan-type-tag.pm { background: #f6ffed; color: #52c41a; }
.plan-status-tag { font-size: 20rpx; padding: 4rpx 10rpx; border-radius: 6rpx; }
.status-pending { background: #fff7e6; color: #fa8c16; }
.status-scheduled { background: #e6f7ff; color: #1890ff; }
.status-done { background: #f6ffed; color: #52c41a; }
.status-skipped { background: #f5f5f5; color: #999; }
.status-cancelled { background: #fff1f0; color: #f5222d; }
.plan-date { font-size: 26rpx; color: #666; margin-bottom: 8rpx; }
.plan-customer { font-size: 30rpx; font-weight: 600; color: #333; margin-bottom: 6rpx; }
.plan-instrument { font-size: 24rpx; color: #666; margin-bottom: 8rpx; }
.plan-engineer { font-size: 24rpx; color: #666; display: flex; align-items: center; gap: 8rpx; }
.engineer-icon { font-size: 28rpx; }
.plan-task { font-size: 24rpx; color: #666; margin-top: 8rpx; display: flex; align-items: center; gap: 8rpx; }
.task-tag { background: #e6f7ff; color: #1890ff; font-size: 20rpx; padding: 2rpx 8rpx; border-radius: 4rpx; }
</style>
