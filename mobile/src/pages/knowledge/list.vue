<template>
  <view class="page">
    <view class="search-bar">
      <input class="search-input" v-model="keyword" placeholder="搜索故障关键字 / 仪器型号" @confirm="reload" />
      <text v-if="keyword" class="search-clear" @click="clearKw">✕</text>
    </view>

    <scroll-view class="type-tabs" scroll-x>
      <view
        v-for="t in typeOptions"
        :key="t.key"
        class="type-tab"
        :class="{ active: typeFilter === t.key }"
        @click="selectType(t.key)"
      >{{ t.label }}</view>
    </scroll-view>

    <view v-if="loading && list.length === 0" class="empty">加载中…</view>
    <view v-else-if="list.length === 0" class="empty">暂无文档</view>
    <view v-else>
      <view v-for="d in list" :key="d.id" class="card" @click="open(d)">
        <view class="card-head">
          <text class="type-tag" :class="'tag-' + (d.docType || 'other').toLowerCase()">{{ typeLabel(d.docType) }}</text>
          <text v-if="d.featured === 1" class="featured">⭐ 精选</text>
        </view>
        <view class="title">{{ d.title }}</view>
        <view class="meta">
          <text v-if="d.brand">{{ d.brand }}</text>
          <text v-if="d.model">· {{ d.model }}</text>
          <text v-if="d.category">· {{ d.category }}</text>
        </view>
        <view v-if="d.summary" class="summary">{{ d.summary }}</view>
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
const hasMore = ref(false)
const keyword = ref('')
const typeFilter = ref('')

const typeOptions = [
  { key: '', label: '全部' },
  { key: 'MANUAL', label: '厂商手册' },
  { key: 'CASE', label: '历史案例' },
  { key: 'EXPERT', label: '专家经验' },
  { key: 'SOP', label: 'SOP' },
]

function typeLabel(t) {
  return ({ MANUAL: '手册', CASE: '案例', EXPERT: '经验', SOP: 'SOP' })[t] || t || '其它'
}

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
    const d = await http.get('/knowledge/docs', {
      keyword: keyword.value || undefined,
      docType: typeFilter.value || undefined,
      page: page.value,
      size: 20,
    })
    const rows = d.list || []
    list.value.push(...rows)
    total.value = Number(d.total || 0)
    hasMore.value = list.value.length < total.value
  } finally { loading.value = false }
}

function selectType(k) {
  typeFilter.value = k
  reload()
}
function clearKw() { keyword.value = ''; reload() }

function open(d) {
  // 简化:直接用 alert 展示内容;后续可做详情页
  uni.showModal({
    title: d.title,
    content: d.content || d.summary || '(无正文)',
    showCancel: false,
    confirmText: '关闭',
  })
}
</script>

<style lang="scss">
.page { padding: 16rpx; }
.search-bar { position: relative; padding-bottom: 12rpx; }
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
.type-tabs {
  white-space: nowrap;
  padding: 8rpx 0 16rpx;
}
.type-tab {
  display: inline-block;
  padding: 10rpx 26rpx;
  margin-right: 12rpx;
  background: #fff;
  color: #606266;
  font-size: 26rpx;
  border-radius: 24rpx;
}
.type-tab.active { background: #1890ff; color: #fff; }

.card {
  background: #fff;
  border-radius: 10rpx;
  padding: 20rpx 24rpx;
  margin-bottom: 12rpx;
}
.card-head {
  display: flex; justify-content: space-between; align-items: center;
  margin-bottom: 10rpx;
}
.type-tag {
  font-size: 22rpx; padding: 4rpx 14rpx; border-radius: 4rpx;
}
.tag-manual { background: #ecf5ff; color: #409eff; }
.tag-case { background: #f0f9eb; color: #67c23a; }
.tag-expert { background: #fdf6ec; color: #e6a23c; }
.tag-sop { background: #f4f4f5; color: #909399; }
.featured { font-size: 22rpx; color: #e6a23c; }
.title { font-size: 30rpx; font-weight: 500; color: #1f2d3d; }
.meta { font-size: 24rpx; color: #606266; margin-top: 6rpx; }
.meta text { margin-right: 4rpx; }
.summary {
  font-size: 24rpx; color: #909399;
  margin-top: 8rpx; line-height: 1.5;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical;
  overflow: hidden;
}
.empty { text-align: center; color: #909399; padding: 80rpx 0; }
.load-more {
  text-align: center; padding: 24rpx 0;
  color: #1890ff; font-size: 26rpx;
}
</style>
