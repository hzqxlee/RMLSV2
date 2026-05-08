<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!customer" class="empty">客户不存在</view>
    <template v-else>
      <!-- 基本信息 -->
      <view class="card">
        <view class="card-head">
          <text class="name">{{ customer.shortName || customer.name }}</text>
          <text v-if="customer.customerLevel" class="lvl" :class="'lvl-' + customer.customerLevel.toLowerCase()">{{ customer.customerLevel }}</text>
        </view>
        <view v-if="customer.shortName && customer.name !== customer.shortName" class="full-name">{{ customer.name }}</view>
        <view class="info-grid">
          <view class="info-item"><text class="info-lbl">区域</text><text class="info-val">{{ customer.regionName || customer.region || '—' }}</text></view>
          <view class="info-item"><text class="info-lbl">行业</text><text class="info-val">{{ customer.industry || '—' }}</text></view>
          <view class="info-item" style="grid-column:span 2"><text class="info-lbl">地址</text><text class="info-val">{{ customer.address || '—' }}</text></view>
        </view>
      </view>

      <!-- 合同列表 -->
      <view class="card">
        <view class="section-title">合同 ({{ contracts.length }})</view>
        <view v-if="contracts.length === 0" class="empty-sm">暂无合同</view>
        <view v-for="c in contracts" :key="c.id" class="list-item">
          <view class="li-top">
            <text class="li-main">{{ c.contractNo || '—' }}</text>
            <text class="li-tag" :class="'st-' + (c.status || '').toLowerCase()">{{ contractStatusLabel(c.status) }}</text>
          </view>
          <view class="li-sub">{{ contractTypeLabel(c.contractType) }} · {{ c.startDate || '—' }} 至 {{ c.endDate || '—' }}</view>
        </view>
      </view>

      <!-- 仪器列表 -->
      <view class="card">
        <view class="section-title">仪器 ({{ instruments.length }})</view>
        <view v-if="instruments.length === 0" class="empty-sm">暂无仪器</view>
        <view v-for="i in instruments" :key="i.id" class="list-item" @click="goInstrument(i)">
          <view class="li-top">
            <text class="li-main">{{ i.brand }} {{ i.model }}</text>
            <text v-if="i.coverage_status" class="li-tag" :class="'cov-' + (i.coverage_status || '').toLowerCase()">{{ coverageLabel(i.coverage_status) }}</text>
          </view>
          <view class="li-sub">SN: {{ i.serial_no || '—' }} · {{ i.category || '—' }}</view>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http from '../../api/http'

const loading = ref(false)
const customer = ref(null)
const contracts = ref([])
const instruments = ref([])
const customerId = ref(null)

onLoad((query) => {
  customerId.value = query.id
  if (customerId.value) load()
})

async function load() {
  loading.value = true
  try {
    const [c, contractsData, instrumentsData] = await Promise.all([
      http.get('/customers/' + customerId.value).catch(() => null),
      http.get('/customers/' + customerId.value + '/contracts').catch(() => []),
      http.get('/customers/' + customerId.value + '/instruments').catch(() => []),
    ])
    customer.value = c
    contracts.value = Array.isArray(contractsData) ? contractsData : []
    instruments.value = Array.isArray(instrumentsData) ? instrumentsData : []
  } finally { loading.value = false }
}

function contractStatusLabel(s) {
  return ({ DRAFT: '草稿', PENDING_APPROVAL: '待审批', ACTIVE: '执行中', EXPIRED: '已到期', TERMINATED: '已终止' })[s] || s || '—'
}
function contractTypeLabel(t) {
  return ({ AMC: '包年维保', REPAIR: '按次维修', RELOCATION: '搬迁' })[t] || t || '—'
}
function coverageLabel(s) {
  return ({ AMC: 'AMC在保', WARRANTY: '维修质保', EXPIRED: '已过保' })[s] || s || '—'
}

function goInstrument(i) {
  // 可跳转仪器详情（如果有的话）
  uni.showToast({ title: i.brand + ' ' + i.model, icon: 'none' })
}
</script>

<style lang="scss">
.page { padding: 24rpx; }
.empty { text-align: center; color: #909399; padding: 100rpx 0; font-size: 26rpx; }
.empty-sm { text-align: center; color: #909399; font-size: 24rpx; padding: 20rpx 0; }

.card { background: #fff; border-radius: 10rpx; padding: 24rpx; margin-bottom: 16rpx; }
.card-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8rpx; }
.name { font-size: 32rpx; font-weight: 600; color: #1f2d3d; }
.full-name { font-size: 22rpx; color: #909399; margin-bottom: 12rpx; }
.lvl { font-size: 22rpx; padding: 2rpx 12rpx; border-radius: 4rpx; }
.lvl-vip { background: #f56c6c; color: #fff; }
.lvl-a { background: #fdf6ec; color: #e6a23c; }
.lvl-b { background: #ecf5ff; color: #409eff; }
.lvl-c { background: #f4f4f5; color: #909399; }

.info-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8rpx 16rpx; margin-top: 12rpx; }
.info-item { display: flex; gap: 8rpx; font-size: 24rpx; }
.info-lbl { color: #909399; flex-shrink: 0; }
.info-val { color: #1f2d3d; }

.section-title { font-size: 26rpx; font-weight: 600; color: #1f2d3d; margin-bottom: 12rpx; padding-bottom: 8rpx; border-bottom: 1rpx solid #ebeef5; }
.list-item { padding: 12rpx 0; border-bottom: 1rpx solid #f5f7fa; }
.list-item:last-child { border-bottom: 0; }
.li-top { display: flex; justify-content: space-between; align-items: center; }
.li-main { font-size: 26rpx; color: #1f2d3d; font-weight: 500; }
.li-sub { font-size: 22rpx; color: #909399; margin-top: 4rpx; }
.li-tag { font-size: 20rpx; padding: 2rpx 10rpx; border-radius: 4rpx; }
.st-active { background: #f0f9eb; color: #67c23a; }
.st-draft { background: #f4f4f5; color: #909399; }
.st-pending_approval { background: #fdf6ec; color: #e6a23c; }
.st-expired { background: #fef0f0; color: #f56c6c; }
.st-terminated { background: #f4f4f5; color: #909399; }
.cov-amc { background: #f0f9eb; color: #67c23a; }
.cov-warranty { background: #ecf5ff; color: #409eff; }
.cov-expired { background: #fdf6ec; color: #e6a23c; }
</style>
