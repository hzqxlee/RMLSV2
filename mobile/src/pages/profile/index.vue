<template>
  <view class="page">
    <!-- 用户信息 -->
    <view class="user-card">
      <view class="avatar">{{ initial }}</view>
      <view class="name">{{ auth.displayName }}</view>
      <view class="role">{{ auth.roleLabel }} · {{ auth.user?.username }}</view>
    </view>

    <!-- 菜单 -->
    <view class="menu">
      <view class="menu-item" @click="goChangePassword">
        <text class="mi-icon">🔒</text>
        <text class="mi-label">修改密码</text>
        <text class="mi-chevron">›</text>
      </view>
      <view v-if="auth.isBoss" class="menu-item" @click="goCustomers">
        <text class="mi-icon">👥</text>
        <text class="mi-label">客户速查</text>
        <text class="mi-chevron">›</text>
      </view>
      <view class="menu-item" @click="goKnowledge">
        <text class="mi-icon">📚</text>
        <text class="mi-label">知识库</text>
        <text class="mi-chevron">›</text>
      </view>
      <view class="menu-item" @click="goAI">
        <text class="mi-icon">✨</text>
        <text class="mi-label">AI 问诊</text>
        <text class="mi-chevron">›</text>
      </view>
      <view class="menu-item" @click="goExpense">
        <text class="mi-icon">💰</text>
        <text class="mi-label">我的报销</text>
        <text class="mi-chevron">›</text>
      </view>
    </view>

    <view class="menu">
      <view class="menu-item about">
        <text class="mi-label">版本</text>
        <text class="mi-value">RMSV2 现场 · 0.1</text>
      </view>
    </view>

    <button class="btn-logout" @click="doLogout">退出登录</button>

    <!-- 修改密码 弹窗 -->
    <view v-if="pwdDlg" class="modal-mask" @click="closePwd">
      <view class="modal-sheet" @click.stop>
        <view class="modal-title">修改密码</view>
        <view class="form-row">
          <text class="form-label">当前密码</text>
          <input class="form-input" password v-model="pwdForm.oldPassword" placeholder="输入当前密码" />
        </view>
        <view class="form-row">
          <text class="form-label">新密码</text>
          <input class="form-input" password v-model="pwdForm.newPassword" placeholder="至少 6 位" />
        </view>
        <view class="form-row">
          <text class="form-label">确认新密码</text>
          <input class="form-input" password v-model="pwdForm.confirm" placeholder="再输入一遍" />
        </view>
        <view class="modal-actions">
          <button class="btn ghost" size="mini" @click="closePwd">取消</button>
          <button class="btn primary" size="mini" :disabled="submitting" @click="submitPwd">保存</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import http from '../../api/http'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const initial = computed(() => (auth.displayName || auth.user?.username || '?').slice(0, 1))

const pwdDlg = ref(false)
const submitting = ref(false)
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirm: '' })

function goChangePassword() { pwdDlg.value = true }
function closePwd() {
  pwdDlg.value = false
  pwdForm.oldPassword = ''; pwdForm.newPassword = ''; pwdForm.confirm = ''
}
async function submitPwd() {
  if (!pwdForm.oldPassword) { uni.showToast({ title: '请输入当前密码', icon: 'none' }); return }
  if (!pwdForm.newPassword || pwdForm.newPassword.length < 6) {
    uni.showToast({ title: '新密码至少 6 位', icon: 'none' }); return
  }
  if (pwdForm.newPassword !== pwdForm.confirm) {
    uni.showToast({ title: '两次输入的新密码不一致', icon: 'none' }); return
  }
  submitting.value = true
  try {
    await http.post('/auth/change-password', {
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    })
    uni.showToast({ title: '已修改,请重新登录', icon: 'success' })
    setTimeout(() => {
      auth.logout()
      uni.reLaunch({ url: '/pages/login/index' })
    }, 800)
  } finally { submitting.value = false }
}

function goCustomers() { uni.navigateTo({ url: '/pages/customer/list' }) }
function goKnowledge() { uni.navigateTo({ url: '/pages/knowledge/list' }) }
function goAI() { uni.navigateTo({ url: '/pages/ai/diagnose' }) }
function goExpense() { uni.navigateTo({ url: '/pages/expense/list' }) }

function doLogout() {
  uni.showModal({
    title: '提示', content: '确定退出登录?',
    success: (r) => {
      if (r.confirm) {
        auth.logout()
        uni.reLaunch({ url: '/pages/login/index' })
      }
    },
  })
}
</script>

<style lang="scss">
.page { padding: 24rpx 16rpx 100rpx; }
.user-card {
  background: linear-gradient(135deg, #001529 0%, #1890ff 100%);
  color: #fff;
  padding: 60rpx 40rpx;
  border-radius: 12rpx;
  text-align: center;
  margin-bottom: 24rpx;
}
.avatar {
  width: 120rpx;
  height: 120rpx;
  line-height: 120rpx;
  background: rgba(255, 255, 255, 0.2);
  border-radius: 50%;
  font-size: 50rpx;
  margin: 0 auto 20rpx;
  display: block;
}
.name { font-size: 36rpx; font-weight: 500; }
.role { font-size: 24rpx; color: #8fb3e0; margin-top: 8rpx; }

.menu {
  background: #fff;
  border-radius: 10rpx;
  margin-bottom: 20rpx;
  overflow: hidden;
}
.menu-item {
  display: flex;
  align-items: center;
  padding: 28rpx 24rpx;
  border-bottom: 1rpx solid #f5f7fa;
  font-size: 28rpx;
}
.menu-item:last-child { border-bottom: 0; }
.mi-icon { margin-right: 16rpx; font-size: 32rpx; }
.mi-label { flex: 1; color: #1f2d3d; }
.mi-chevron { color: #c0c4cc; font-size: 32rpx; }
.mi-value { color: #909399; font-size: 24rpx; }
.about { color: #909399; }

.btn-logout {
  width: 100%;
  height: 88rpx;
  margin-top: 24rpx;
  background: #fff;
  color: #f56c6c;
  border: 0;
  font-size: 30rpx;
  border-radius: 10rpx;
}

/* 弹窗 */
.modal-mask {
  position: fixed; inset: 0;
  background: rgba(0,0,0,0.5);
  display: flex; align-items: flex-end;
  z-index: 999;
}
.modal-sheet {
  width: 100%; background: #fff;
  border-radius: 24rpx 24rpx 0 0;
  padding: 28rpx 32rpx 40rpx;
}
.modal-title {
  font-size: 32rpx; font-weight: 600; text-align: center;
  padding-bottom: 20rpx; border-bottom: 1rpx solid #ebeef5;
  margin-bottom: 20rpx;
}
.form-row { display: flex; align-items: center; padding: 16rpx 0; }
.form-label { width: 180rpx; font-size: 26rpx; color: #606266; }
.form-input {
  flex: 1; height: 64rpx; padding: 0 16rpx;
  font-size: 28rpx; background: #f5f7fa;
  border: 1rpx solid #ebeef5; border-radius: 6rpx; box-sizing: border-box;
}
.modal-actions { display: flex; gap: 16rpx; margin-top: 20rpx; }
.btn { flex: 1; height: 72rpx; font-size: 28rpx; border-radius: 8rpx; border: 0; }
.btn.primary { background: #1890ff; color: #fff; }
.btn.primary[disabled] { background: #a0cfff; }
.btn.ghost { background: #fff; color: #606266; border: 1rpx solid #ebeef5; }
</style>
