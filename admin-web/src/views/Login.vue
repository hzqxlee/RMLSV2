<template>
  <div class="login-wrap">
    <div class="login-card">
      <div class="login-head">
        <div class="logo">RMSV2</div>
        <div class="sub">仪器维修服务管理系统</div>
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
        <el-button type="primary" size="large" style="width:100%" :loading="submitting" @click="submit">登录</el-button>
      </el-form>
      <div class="hint">
        <div style="font-weight:500; margin-bottom:8px">测试账号 · 点击一键填入</div>
        <div class="quick-row">
          <el-button size="small" @click="fill('boss')">老板 boss</el-button>
          <el-button size="small" @click="fill('staff1')">后勤 staff1</el-button>
          <el-button size="small" @click="fill('eng1')">工程师 eng1</el-button>
        </div>
        <div style="margin-top:6px; color:#c0c4cc">密码都是 123456</div>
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
  display: flex; align-items: center; justify-content: center;
  background: linear-gradient(135deg, #1890ff 0%, #001529 100%);
}
.login-card {
  width: 380px; padding: 36px 32px;
  background: #fff; border-radius: 8px;
  box-shadow: 0 10px 40px rgba(0,0,0,0.2);
}
.login-head { text-align: center; margin-bottom: 28px; }
.logo { font-size: 28px; font-weight: 600; color: #1f2d3d; }
.sub { font-size: 13px; color: #909399; margin-top: 4px; }
.hint {
  margin-top: 24px; padding-top: 16px; border-top: 1px dashed #ebeef5;
  font-size: 12px; color: #909399; line-height: 1.8;
}
.quick-row { display: flex; gap: 6px; flex-wrap: wrap; }
</style>
