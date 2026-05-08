<template>
  <view class="login-page">
    <view class="logo">
      <view class="logo-main">RMSV2</view>
      <view class="logo-sub">仪器维修服务 · 现场版</view>
    </view>

    <view class="form-card">
      <view class="form-item">
        <text class="label">用户名</text>
        <input v-model="form.username" class="input" placeholder="请输入用户名" auto-focus />
      </view>
      <view class="form-item">
        <text class="label">密码</text>
        <input v-model="form.password" class="input" password placeholder="请输入密码" @confirm="doLogin" />
      </view>
      <button class="btn-primary" :loading="loading" :disabled="loading" @click="doLogin">登录</button>

      <view class="quick-login">
        <text class="quick-hint">快速登录(测试环境)</text>
        <view class="quick-row">
          <button class="btn-quick" size="mini" @click="quick('boss')">老板 boss</button>
          <button class="btn-quick" size="mini" @click="quick('staff1')">后勤 staff1</button>
          <button class="btn-quick" size="mini" @click="quick('eng1')">工程师 eng1</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { reactive, ref } from 'vue'
import http from '../../api/http'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

async function doLogin() {
  if (!form.username || !form.password) {
    uni.showToast({ title: '请输入用户名和密码', icon: 'none' })
    return
  }
  loading.value = true
  try {
    const d = await http.post('/auth/login', {
      username: form.username.trim(),
      password: form.password,
    }, { skipAuth: true })
    // d = { user, token }
    const roles = d.user?.roles || []
    if (roles.includes('STAFF') && !roles.includes('BOSS') && !roles.includes('ENGINEER')) {
      // 纯后勤不需要 App(project_client_platform 约定)
      uni.showModal({
        title: '提示',
        content: '后勤账号请在电脑浏览器打开管理台',
        showCancel: false,
      })
      return
    }
    auth.setSession(d.token, d.user)
    uni.switchTab({ url: '/pages/index/index' })
  } catch (_) {
    // http.js 已经 toast 过错误,这里不重复
  } finally {
    loading.value = false
  }
}

function quick(name) {
  form.username = name
  form.password = '123456'
  doLogin()
}
</script>

<style lang="scss">
.login-page {
  min-height: 100vh;
  background: linear-gradient(180deg, #001529 0%, #003366 60%, #f5f7fa 100%);
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 140rpx 40rpx 40rpx;
  box-sizing: border-box;
}
.logo {
  color: #fff;
  text-align: center;
  margin-bottom: 60rpx;
}
.logo-main {
  font-size: 56rpx;
  font-weight: 700;
  letter-spacing: 4rpx;
  line-height: 1.1;
}
.logo-sub {
  font-size: 24rpx;
  color: #8fb3e0;
  margin-top: 12rpx;
  letter-spacing: 3rpx;
}
.form-card {
  width: 100%;
  background: #fff;
  border-radius: 12rpx;
  padding: 40rpx 36rpx 32rpx;
  box-shadow: 0 4rpx 20rpx rgba(0, 0, 0, 0.12);
}
.form-item {
  margin-bottom: 28rpx;
}
.label {
  display: block;
  font-size: 26rpx;
  color: #606266;
  margin-bottom: 10rpx;
}
.input {
  width: 100%;
  height: 80rpx;
  padding: 0 20rpx;
  font-size: 30rpx;
  background: #f5f7fa;
  border: 1rpx solid #ebeef5;
  border-radius: 8rpx;
  box-sizing: border-box;
}
.btn-primary {
  width: 100%;
  height: 84rpx;
  margin-top: 24rpx;
  background: #1890ff;
  color: #fff;
  border: 0;
  border-radius: 8rpx;
  font-size: 32rpx;
  font-weight: 500;
}
.btn-primary[disabled] {
  background: #a0cfff;
  color: #fff;
}
.quick-login {
  margin-top: 40rpx;
  padding-top: 28rpx;
  border-top: 1rpx dashed #ebeef5;
  text-align: center;
}
.quick-hint {
  font-size: 22rpx;
  color: #909399;
}
.quick-row {
  display: flex;
  gap: 16rpx;
  margin-top: 20rpx;
  justify-content: center;
}
.btn-quick {
  flex: 1;
  font-size: 24rpx;
  height: 56rpx;
  line-height: 56rpx;
  background: #ecf5ff;
  color: #409eff;
  border: 1rpx solid #d9ecff;
  border-radius: 6rpx;
  padding: 0 10rpx;
}
</style>
