<template>
  <div class="login-wrap">
    <div class="login-left">
      <div class="login-brand">
        <div class="brand-icon">R</div>
        <div class="brand-text">RMSV2</div>
      </div>
      <div class="login-tagline">仪器维修服务管理系统</div>
      <div class="login-desc">智能化设备维保平台，覆盖合同管理、任务调度、成本核算全流程</div>
    </div>
    <div class="login-right">
      <div class="login-card">
        <div class="login-head">
          <div class="login-title">欢迎回来</div>
          <div class="login-subtitle">登录你的账号</div>
        </div>
        <el-form :model="form" :rules="rules" ref="formRef" @keyup.enter="submit">
          <el-form-item prop="username">
            <el-input v-model="form.username" placeholder="用户名" size="large" autofocus>
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item prop="password">
            <el-input v-model="form.password" type="password" placeholder="密码" size="large" show-password>
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-button type="primary" size="large" style="width:100%; height:44px; font-size:15px; border-radius:10px" :loading="submitting" @click="submit">登录</el-button>
        </el-form>
        <div class="hint">
          <div class="hint-title">测试账号</div>
          <div class="quick-row">
            <el-button size="small" @click="fill('boss')">老板 boss</el-button>
            <el-button size="small" @click="fill('staff1')">后勤 staff1</el-button>
            <el-button size="small" @click="fill('eng1')">工程师 eng1</el-button>
          </div>
          <div class="hint-pwd">密码都是 123456</div>
        </div>
      </div>
    </div>
  </div>
</template>
<script setup>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const form = ref({ username: '', password: '' })
const formRef = ref(null)
const submitting = ref(false)
const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}
function fill(username) {
  form.value.username = username
  form.value.password = '123456'
  submit()
}

async function submit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    const data = await http.post('/auth/login', form.value)
    auth.login(data.token, data.user)
    ElMessage.success(`欢迎回来，${data.user.realName || data.user.username}`)
    const next = route.query.redirect || '/dashboard'
    router.replace(next)
  } finally { submitting.value = false }
}
</script>
<style scoped>
.login-wrap {
  width: 100vw; height: 100vh;
  display: flex;
  background: var(--rms-c-bg-card, #fff);
  transition: background 0.3s ease;
}
.login-left {
  flex: 1;
  background: linear-gradient(160deg, #4f6ef7 0%, #7c5cfc 50%, #a78bfa 100%);
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 60px 80px;
  color: #fff;
  position: relative;
  overflow: hidden;
}
.login-left::before {
  content: '';
  position: absolute;
  top: -30%; right: -20%;
  width: 500px; height: 500px;
  background: rgba(255,255,255,0.06);
  border-radius: 50%;
}
.login-left::after {
  content: '';
  position: absolute;
  bottom: -20%; left: -10%;
  width: 400px; height: 400px;
  background: rgba(255,255,255,0.04);
  border-radius: 50%;
}
.login-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 32px;
  position: relative;
  z-index: 1;
}
.brand-icon {
  width: 44px; height: 44px;
  background: rgba(255,255,255,0.2);
  border-radius: 12px;
  display: flex; align-items: center; justify-content: center;
  font-weight: 700; font-size: 22px;
  backdrop-filter: blur(10px);
}
.brand-text {
  font-size: 28px;
  font-weight: 700;
  letter-spacing: 1px;
}
.login-tagline {
  font-size: 36px;
  font-weight: 700;
  line-height: 1.3;
  margin-bottom: 16px;
  position: relative;
  z-index: 1;
}
.login-desc {
  font-size: 16px;
  opacity: 0.8;
  line-height: 1.6;
  max-width: 400px;
  position: relative;
  z-index: 1;
}
.login-right {
  width: 480px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
}
.login-card {
  width: 100%;
  max-width: 360px;
}
.login-head {
  margin-bottom: 32px;
}
.login-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--rms-c-text, #1a1a2e);
  margin-bottom: 6px;
}
.login-subtitle {
  font-size: 14px;
  color: var(--rms-c-text-weak, #8f90a6);
}
.hint {
  margin-top: 28px;
  padding-top: 20px;
  border-top: 1px solid var(--rms-c-border, #e8e8ed);
}
.hint-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--rms-c-text-weak, #8f90a6);
  margin-bottom: 10px;
  text-transform: uppercase;
  letter-spacing: 1px;
}
.quick-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.quick-row .el-button {
  border-radius: 8px;
}
.hint-pwd {
  margin-top: 8px;
  font-size: 12px;
  color: var(--rms-c-text-placeholder, #babadf);
}
</style>
