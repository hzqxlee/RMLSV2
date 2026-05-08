<template>
  <view class="page">
    <view class="card">
      <view class="card-title">基本信息</view>
      <view class="form-row">
        <text class="form-label">申请原因</text>
        <input class="form-input" v-model="form.reason" placeholder="例如:HP6890 点火线圈紧急更换" />
      </view>
      <view class="form-row">
        <text class="form-label">优先级</text>
        <picker :value="priorityIdx" :range="PRIORITIES" range-key="label" @change="e => priorityIdx = +e.detail.value">
          <view class="picker-trigger">{{ PRIORITIES[priorityIdx].label }}</view>
        </picker>
      </view>
      <view class="form-row" v-if="taskId">
        <text class="form-label">关联任务</text>
        <text class="val">{{ taskNo || '任务 #' + taskId }}</text>
      </view>
    </view>

    <view class="card">
      <view class="card-title">
        采购明细
        <text class="add-btn" @click="addItem">+ 添加一项</text>
      </view>

      <view v-for="(it, idx) in form.items" :key="idx" class="item-block">
        <view class="item-head">
          <text class="item-no">#{{ idx + 1 }}</text>
          <text v-if="form.items.length > 1" class="item-remove" @click="removeItem(idx)">删除</text>
        </view>
        <view class="form-row">
          <text class="form-label">品名</text>
          <input class="form-input" v-model="it.name" placeholder="例:HP6890 点火线圈" />
        </view>
        <view class="form-row">
          <text class="form-label">规格</text>
          <input class="form-input" v-model="it.spec" placeholder="可选,如 19256-60010" />
        </view>
        <view class="form-row">
          <text class="form-label">数量</text>
          <input type="digit" class="form-input" v-model="it.qty" placeholder="1" />
        </view>
        <view class="form-row">
          <text class="form-label">单价(元)</text>
          <input type="digit" class="form-input" v-model="it.estUnitPrice" placeholder="预估单价" />
        </view>
        <view class="form-row">
          <text class="form-label">电商链接</text>
          <input class="form-input" v-model="it.sourceUrl" placeholder="粘贴淘宝/京东/咸鱼链接" />
        </view>
        <view class="link-tools">
          <button class="parse-btn" size="mini" :disabled="parsingIdx === idx" @click="parseItemLink(idx)">
            {{ parsingIdx === idx ? '解析中' : '解析链接' }}
          </button>
          <text class="platform-tag">{{ platformLabel(it.sourcePlatform || detectPlatform(it.sourceUrl)) }}</text>
          <text v-if="it.sourceTitle || it.sellerName" class="source-hint">{{ itemSourceHint(it) }}</text>
        </view>
      </view>
    </view>

    <view class="total-bar">
      <text>预估总金额</text>
      <text class="total-val">¥{{ fmtMoney(totalEstimated) }}</text>
    </view>

    <view class="foot-bar">
      <button class="btn ghost" @click="goBack">取消</button>
      <button class="btn primary" :disabled="submitting" @click="submit">提交申请</button>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http from '../../api/http'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const submitting = ref(false)
const parsingIdx = ref(-1)
const taskId = ref(null)
const taskNo = ref('')

const PRIORITIES = [
  { value: 'NORMAL', label: '普通' },
  { value: 'URGENT', label: '紧急' },
  { value: 'CRITICAL', label: '重大' },
]
const priorityIdx = ref(0)

const form = reactive({
  reason: '',
  items: [newItem()],
})

function newItem() {
  return {
    name: '', spec: '', qty: '1', unit: '个', estUnitPrice: '',
    sourceUrl: '', sourcePlatform: 'OFFLINE', sourceTitle: '',
    sourcePrice: null, sellerName: '', sellerRating: '',
  }
}
function addItem() { form.items.push(newItem()) }
function removeItem(i) { form.items.splice(i, 1) }

const totalEstimated = computed(() =>
  form.items.reduce((sum, it) => sum + (Number(it.qty) * Number(it.estUnitPrice) || 0), 0)
)

function fmtMoney(n) { return Number(n || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) }

onLoad((q) => {
  if (q?.taskId) {
    taskId.value = q.taskId
    taskNo.value = q.taskNo || ''
  }
})

async function parseItemLink(idx) {
  const it = form.items[idx]
  if (!it?.sourceUrl?.trim()) {
    uni.showToast({ title: '请先粘贴商品链接', icon: 'none' })
    return
  }
  parsingIdx.value = idx
  try {
    const parsed = await http.post('/purchase-requests/parse-link', { url: it.sourceUrl.trim() })
    it.name = parsed.name || it.name
    it.spec = parsed.spec || it.spec || ''
    it.unit = parsed.unit || it.unit || '个'
    it.estUnitPrice = parsed.estUnitPrice != null ? String(parsed.estUnitPrice) : it.estUnitPrice
    it.sourcePlatform = parsed.sourcePlatform || detectPlatform(it.sourceUrl)
    it.sourceUrl = parsed.sourceUrl || it.sourceUrl
    it.sourceTitle = parsed.sourceTitle || ''
    it.sourcePrice = parsed.sourcePrice ?? parsed.estUnitPrice ?? null
    it.sellerName = parsed.sellerName || ''
    it.sellerRating = parsed.sellerRating || ''
    if (!form.reason && it.name) form.reason = `采购 ${it.name}`
    uni.showToast({ title: '已解析链接', icon: 'success' })
  } finally {
    parsingIdx.value = -1
  }
}

async function submit() {
  if (!form.reason || form.reason.trim().length < 2) {
    uni.showToast({ title: '请填写申请原因', icon: 'none' })
    return
  }
  const validItems = form.items.filter(it => it.name?.trim())
  if (validItems.length === 0) {
    uni.showToast({ title: '至少添加一项采购明细', icon: 'none' })
    return
  }

  submitting.value = true
  try {
    await http.post('/purchase-requests', {
      applicantId: auth.user?.id,
      applicantName: auth.displayName,
      taskId: taskId.value || undefined,
      reqType: 'PARTS',
      priority: PRIORITIES[priorityIdx.value].value,
      reason: form.reason.trim(),
      items: validItems.map(it => ({
        name: it.name.trim(),
        spec: it.spec?.trim() || '',
        qty: Number(it.qty) || 1,
        unit: it.unit || '个',
        estUnitPrice: Number(it.estUnitPrice) || 0,
        sourceUrl: it.sourceUrl?.trim() || '',
        sourcePlatform: it.sourcePlatform || detectPlatform(it.sourceUrl),
        sourceTitle: it.sourceTitle || '',
        sourcePrice: it.sourcePrice || null,
        sellerName: it.sellerName || '',
        sellerRating: it.sellerRating || '',
      })),
    })
    uni.showToast({ title: '已提交,等待审批', icon: 'success' })
    setTimeout(() => uni.navigateBack(), 800)
  } finally { submitting.value = false }
}

function detectPlatform(url) {
  if (!url) return 'OFFLINE'
  const u = url.toLowerCase()
  if (u.includes('taobao.com') || u.includes('tmall.com')) return 'TAOBAO'
  if (u.includes('xianyu.com') || u.includes('goofish.com')) return 'XIANYU'
  if (u.includes('jd.com')) return 'JD'
  if (u.includes('pinduoduo.com') || u.includes('yangkeduo.com')) return 'PDD'
  if (u.includes('1688.com')) return 'ALI1688'
  return 'OFFLINE'
}

function platformLabel(platform) {
  return { TAOBAO: '淘宝', XIANYU: '咸鱼', JD: '京东', PDD: '拼多多', ALI1688: '1688', OFFLINE: '线下/未知' }[platform] || '未知'
}

function itemSourceHint(it) {
  const parts = []
  if (it.sourceTitle) parts.push(it.sourceTitle)
  if (it.sellerName) parts.push(`卖家:${it.sellerName}`)
  return parts.join(' · ')
}

function goBack() { uni.navigateBack() }
</script>

<style lang="scss">
.page { padding: 16rpx 16rpx 180rpx; }
.card {
  background: #fff;
  border-radius: 10rpx;
  padding: 20rpx 24rpx;
  margin-bottom: 16rpx;
}
.card-title {
  font-size: 28rpx;
  font-weight: 600;
  color: #1f2d3d;
  padding-bottom: 14rpx;
  margin-bottom: 10rpx;
  border-bottom: 1rpx solid #ebeef5;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.card-title .add-btn {
  font-size: 24rpx;
  color: #1890ff;
  font-weight: 400;
}

.form-row {
  display: flex;
  align-items: center;
  padding: 16rpx 0;
}
.form-label {
  width: 160rpx;
  font-size: 26rpx;
  color: #606266;
}
.form-input {
  flex: 1;
  height: 64rpx;
  padding: 0 16rpx;
  font-size: 28rpx;
  background: #f5f7fa;
  border: 1rpx solid #ebeef5;
  border-radius: 6rpx;
  box-sizing: border-box;
}
.picker-trigger {
  flex: 1;
  height: 64rpx;
  line-height: 64rpx;
  padding: 0 16rpx;
  font-size: 28rpx;
  background: #f5f7fa;
  border: 1rpx solid #ebeef5;
  border-radius: 6rpx;
  color: #1f2d3d;
}
.val { flex: 1; font-size: 28rpx; color: #1f2d3d; }

.item-block {
  padding: 16rpx 0;
  margin-bottom: 12rpx;
  border-bottom: 1rpx dashed #ebeef5;
}
.item-head {
  display: flex;
  justify-content: space-between;
  padding-bottom: 8rpx;
  font-size: 24rpx;
}
.item-no { color: #909399; }
.item-remove { color: #f56c6c; }
.link-tools {
  display: flex;
  align-items: center;
  gap: 12rpx;
  padding: 4rpx 0 8rpx 160rpx;
}
.parse-btn {
  margin: 0;
  height: 52rpx;
  line-height: 52rpx;
  padding: 0 18rpx;
  font-size: 24rpx;
  color: #1890ff;
  background: #ecf5ff;
  border: 1rpx solid #d9ecff;
  border-radius: 6rpx;
}
.parse-btn[disabled] { color: #909399; background: #f5f7fa; border-color: #ebeef5; }
.platform-tag {
  height: 40rpx;
  line-height: 40rpx;
  padding: 0 12rpx;
  font-size: 22rpx;
  color: #606266;
  background: #f5f7fa;
  border-radius: 6rpx;
  flex-shrink: 0;
}
.source-hint {
  flex: 1;
  min-width: 0;
  font-size: 22rpx;
  color: #909399;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.total-bar {
  background: #fff;
  padding: 20rpx 24rpx;
  border-radius: 10rpx;
  display: flex;
  justify-content: space-between;
  font-size: 30rpx;
  color: #1f2d3d;
  font-weight: 500;
}
.total-val { color: #f56c6c; font-feature-settings: 'tnum'; }

.foot-bar {
  position: fixed;
  left: 0; right: 0; bottom: 0;
  display: flex;
  gap: 16rpx;
  padding: 16rpx 24rpx;
  background: #fff;
  border-top: 1rpx solid #ebeef5;
  box-shadow: 0 -2rpx 8rpx rgba(0,0,0,0.04);
}
.btn {
  flex: 1;
  height: 80rpx;
  font-size: 30rpx;
  border-radius: 8rpx;
  border: 0;
}
.btn.primary { background: #1890ff; color: #fff; }
.btn.primary[disabled] { background: #a0cfff; }
.btn.ghost { background: #fff; color: #606266; border: 1rpx solid #ebeef5; }
</style>
