<template>
  <view class="page">
    <view class="search-bar">
      <input class="search-input" v-model="keyword" placeholder="搜索客户名 / 简称" @confirm="reload" />
      <text v-if="keyword" class="search-clear" @click="clearKw">✕</text>
    </view>

    <view v-if="loading && list.length === 0" class="empty">加载中…</view>
    <view v-else-if="list.length === 0" class="empty">暂无客户</view>
    <view v-else>
      <view v-for="c in list" :key="c.id" class="card" @click="open(c)">
        <view class="card-head">
          <text class="name">{{ c.shortName || c.name }}</text>
          <text v-if="c.customerLevel" class="lvl" :class="'lvl-' + c.customerLevel.toLowerCase()">
            {{ levelLabel(c.customerLevel) }}
          </text>
        </view>
        <view v-if="c.shortName && c.name !== c.shortName" class="full-name">{{ c.name }}</view>
        <view class="meta">
          <text>{{ c.regionName || c.region || '—' }}</text>
          <text v-if="c.industry">· {{ c.industry }}</text>
        </view>
        <view v-if="c.address" class="addr">{{ c.address }}</view>
      </view>
    </view>

    <view v-if="hasMore" class="load-more" @click="loadMore">
      {{ loading ? '加载中…' : '加载更多' }}
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import http from '../../api/http'

const loading = ref(false)
const list = ref([])
const page = ref(1)
const total = ref(0)
const keyword = ref('')
const hasMore = ref(false)

onShow(() => {
  if (list.value.length === 0) reload()
})
onPullDownRefresh(async () => { await reload(); uni.stopPullDownRefresh() })

async function reload() {
  page.value = 1
  list.value = []
  await fetch()
}
async function loadMore() {
  if (!hasMore.value || loading.value) return
  page.value += 1
  await fetch()
}
async function fetch() {
  loading.value = true
  try {
    const d = await http.get('/customers', {
      keyword: keyword.value || undefined,
      page: page.value,
      size: 20,
    })
    const rows = d.list || []
    list.value.push(...rows)
    total.value = Number(d.total || 0)
    hasMore.value = list.value.length < total.value
  } finally { loading.value = false }
}

function clearKw() { keyword.value = ''; reload() }
function open(c) {
  uni.showToast({ title: '详情页在建', icon: 'none' })
  // 后续迭代:uni.navigateTo({ url: '/pages/customer/detail?id=' + c.id })
}
function levelLabel(lv) {
  return ({ VIP: 'VIP', A: 'A', B: 'B', C: 'C' })[lv] || lv
}
</script>

<style lang="scss">
.page { padding: 16rpx; }
.search-bar { position: relative; padding-bottom: 16rpx; }
.search-input {
  width: 100%; height: 72rpx;
  padding: 0 60rpx 0 28rpx;
  background: #fff; border-radius: 36rpx;
  font-size: 26rpx; box-sizing: border-box;
}
.search-clear {
  position: absolute; right: 36rpx; top: 20rpx;
  color: #c0c4cc; padding: 8rpx;
}
.card {
  background: #fff;
  border-radius: 10rpx;
  padding: 20rpx 24rpx;
  margin-bottom: 12rpx;
}
.card-head {
  display: flex; justify-content: space-between; align-items: center;
  margin-bottom: 8rpx;
}
.name { font-size: 30rpx; font-weight: 500; color: #1f2d3d; }
.full-name { font-size: 22rpx; color: #909399; margin-bottom: 8rpx; }
.lvl {
  font-size: 22rpx; padding: 2rpx 12rpx;
  border-radius: 4rpx;
}
.lvl-vip { background: #f56c6c; color: #fff; }
.lvl-a { background: #fdf6ec; color: #e6a23c; }
.lvl-b { background: #ecf5ff; color: #409eff; }
.lvl-c { background: #f4f4f5; color: #909399; }
.meta { font-size: 24rpx; color: #606266; margin-top: 4rpx; }
.meta text { margin-right: 8rpx; }
.addr { font-size: 22rpx; color: #909399; margin-top: 6rpx; }
.empty { text-align: center; color: #909399; padding: 80rpx 0; }
.load-more {
  text-align: center;
  padding: 24rpx 0;
  color: #1890ff;
  font-size: 26rpx;
}
</style>
