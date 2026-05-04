<template>
  <view class="page">
    <view class="card">
      <view class="card-title">仪器信息</view>
      <view class="form-row">
        <text class="form-label">品牌</text>
        <input class="form-input" v-model="form.brand" placeholder="如 HP / Agilent / 赛默飞" />
      </view>
      <view class="form-row">
        <text class="form-label">型号</text>
        <input class="form-input" v-model="form.model" placeholder="如 HP6890 / 1260" />
      </view>
    </view>

    <view class="card">
      <view class="card-title">故障描述</view>
      <textarea class="form-textarea" v-model="form.symptom" placeholder="详细描述故障现象,如:开机报 Err 23,点火不成功。越详细越准" />

      <view class="form-row-vert">
        <text class="form-label">历史维修记录(可选)</text>
        <textarea class="form-textarea small" v-model="form.history" placeholder="如:上次 PM 时间 / 已更换过的配件" />
      </view>
    </view>

    <button class="btn-primary" :loading="loading" :disabled="loading || !canSubmit" @click="diagnose">
      开始诊断
    </button>

    <view v-if="result" class="card result-card">
      <view class="card-title">AI 诊断结果(TOP 3 最可能原因)</view>
      <view v-for="(cause, i) in result.causes || []" :key="i" class="cause">
        <view class="cause-head">
          <text class="cause-rank">#{{ i + 1 }}</text>
          <text class="cause-name">{{ cause.cause || cause.name || '—' }}</text>
          <text class="cause-prob" v-if="cause.probability != null">{{ Math.round(cause.probability * 100) }}%</text>
        </view>
        <view v-if="cause.rationale" class="cause-rationale">{{ cause.rationale }}</view>
        <view v-if="cause.suggestedActions && cause.suggestedActions.length" class="actions-list">
          <text class="action-title">建议动作:</text>
          <view v-for="(a, j) in cause.suggestedActions" :key="j" class="action-item">· {{ a }}</view>
        </view>
      </view>
      <view v-if="result.warnings && result.warnings.length" class="warnings">
        ⚠️ {{ result.warnings.join(' / ') }}
      </view>
      <view class="ai-hint">AI 诊断仅供参考,实际维修以工程师判断为准</view>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import http from '../../api/http'

const loading = ref(false)
const result = ref(null)
const form = reactive({ brand: '', model: '', symptom: '', history: '' })

const canSubmit = computed(() =>
  form.brand.trim() && form.model.trim() && form.symptom.trim().length >= 5
)

async function diagnose() {
  if (!canSubmit.value) {
    uni.showToast({ title: '请填写品牌、型号、故障描述(至少 5 字)', icon: 'none' })
    return
  }
  loading.value = true
  result.value = null
  try {
    const d = await http.post('/ai/diagnose', {
      brand: form.brand.trim(),
      model: form.model.trim(),
      symptom: form.symptom.trim(),
      history: form.history?.trim() || null,
    })
    result.value = d
  } finally { loading.value = false }
}
</script>

<style lang="scss">
.page { padding: 16rpx 16rpx 80rpx; }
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
  padding-bottom: 12rpx;
  margin-bottom: 14rpx;
  border-bottom: 1rpx solid #ebeef5;
}

.form-row { display: flex; align-items: center; padding: 12rpx 0; }
.form-row-vert { padding: 12rpx 0; }
.form-label {
  width: 160rpx;
  font-size: 26rpx;
  color: #606266;
}
.form-row-vert .form-label {
  display: block;
  width: auto;
  margin-bottom: 10rpx;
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
.form-textarea {
  width: 100%;
  min-height: 160rpx;
  padding: 16rpx;
  font-size: 28rpx;
  background: #f5f7fa;
  border: 1rpx solid #ebeef5;
  border-radius: 6rpx;
  box-sizing: border-box;
  line-height: 1.5;
}
.form-textarea.small { min-height: 100rpx; font-size: 26rpx; }

.btn-primary {
  width: 100%;
  height: 88rpx;
  background: linear-gradient(135deg, #722ed1, #1890ff);
  color: #fff;
  border: 0;
  font-size: 32rpx;
  font-weight: 500;
  border-radius: 10rpx;
  margin-top: 20rpx;
}
.btn-primary[disabled] { opacity: 0.5; }

.result-card { margin-top: 24rpx; }
.cause {
  padding: 20rpx 0;
  border-bottom: 1rpx dashed #ebeef5;
}
.cause:last-child { border-bottom: 0; }
.cause-head {
  display: flex;
  align-items: center;
  margin-bottom: 8rpx;
}
.cause-rank {
  background: #1890ff;
  color: #fff;
  font-size: 22rpx;
  padding: 4rpx 12rpx;
  border-radius: 4rpx;
  margin-right: 12rpx;
}
.cause-name {
  flex: 1;
  font-size: 28rpx;
  font-weight: 500;
  color: #1f2d3d;
}
.cause-prob {
  font-size: 24rpx;
  color: #409eff;
  font-feature-settings: 'tnum';
}
.cause-rationale {
  font-size: 26rpx;
  color: #606266;
  line-height: 1.6;
  margin-bottom: 10rpx;
}
.actions-list { margin-top: 8rpx; }
.action-title {
  display: block;
  font-size: 24rpx;
  color: #909399;
  margin-bottom: 4rpx;
}
.action-item {
  font-size: 26rpx;
  color: #1f2d3d;
  line-height: 1.7;
  display: block;
}
.warnings {
  margin-top: 16rpx;
  padding: 14rpx;
  background: #fdf6ec;
  color: #e6a23c;
  font-size: 24rpx;
  border-radius: 6rpx;
}
.ai-hint {
  margin-top: 16rpx;
  text-align: center;
  font-size: 22rpx;
  color: #909399;
}
</style>
