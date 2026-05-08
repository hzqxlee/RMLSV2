<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!doc" class="empty">文档不存在</view>
    <template v-else>
      <view class="card">
        <view class="card-head">
          <text class="type-tag" :class="'tag-' + (doc.docType || 'other').toLowerCase()">{{ typeLabel(doc.docType) }}</text>
          <text v-if="doc.isFeatured === 1" class="featured">⭐ 精选</text>
        </view>
        <view class="title">{{ doc.title }}</view>
        <view class="meta">
          <text v-if="doc.brand">{{ doc.brand }}</text>
          <text v-if="doc.model"> · {{ doc.model }}</text>
          <text v-if="doc.category"> · {{ doc.category }}</text>
        </view>
      </view>

      <view class="card" v-if="doc.faultTags">
        <view class="section-title">故障标签</view>
        <view class="tags">
          <text v-for="tag in faultTags" :key="tag" class="fault-tag">{{ tag }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">正文</view>
        <rich-text :nodes="doc.content || doc.summary || '(无正文)'" class="content"></rich-text>
      </view>

      <view class="card footer-info">
        <text class="fi-item">阅读 {{ doc.usageCount || 0 }}</text>
        <text class="fi-item">质量分 {{ doc.qualityScore || '—' }}</text>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref, computed } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http from '../../api/http'

const loading = ref(false)
const doc = ref(null)

const faultTags = computed(() => {
  if (!doc.value?.faultTags) return []
  return doc.value.faultTags.split(/[,，、;；\s]+/).filter(Boolean)
})

function typeLabel(t) {
  return ({ MANUAL: '厂商手册', CASE: '历史案例', EXPERT: '专家经验', SOP: 'SOP' })[t] || t || '其它'
}

onLoad(async (query) => {
  if (!query.id) return
  loading.value = true
  try {
    doc.value = await http.get('/knowledge/docs/' + query.id)
  } catch (_) {} finally { loading.value = false }
})
</script>

<style lang="scss">
.page { padding: 24rpx; }
.empty { text-align: center; color: #909399; padding: 100rpx 0; font-size: 26rpx; }

.card { background: #fff; border-radius: 10rpx; padding: 24rpx; margin-bottom: 16rpx; }
.card-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12rpx; }
.type-tag { font-size: 22rpx; padding: 4rpx 14rpx; border-radius: 4rpx; }
.tag-manual { background: #ecf5ff; color: #409eff; }
.tag-case { background: #f0f9eb; color: #67c23a; }
.tag-expert { background: #fdf6ec; color: #e6a23c; }
.tag-sop { background: #f4f4f5; color: #909399; }
.tag-other { background: #f4f4f5; color: #909399; }
.featured { font-size: 22rpx; color: #e6a23c; }
.title { font-size: 32rpx; font-weight: 600; color: #1f2d3d; margin-bottom: 8rpx; }
.meta { font-size: 24rpx; color: #606266; }

.section-title { font-size: 26rpx; font-weight: 600; color: #1f2d3d; margin-bottom: 12rpx; padding-bottom: 8rpx; border-bottom: 1rpx solid #ebeef5; }
.tags { display: flex; flex-wrap: wrap; gap: 8rpx; }
.fault-tag { font-size: 22rpx; padding: 4rpx 14rpx; background: #fdf6ec; color: #e6a23c; border-radius: 4rpx; }
.content { font-size: 28rpx; color: #1f2d3d; line-height: 1.8; }

.footer-info { display: flex; gap: 24rpx; }
.fi-item { font-size: 22rpx; color: #909399; }
</style>
