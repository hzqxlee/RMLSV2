<template>
  <div style="display:flex; flex-direction:column; align-items:center; justify-content:center; min-height:60vh; text-align:center">
    <div style="font-size:72px; font-weight:700; color:var(--el-color-info-light-5); line-height:1">404</div>
    <div style="margin-top:16px; font-size:16px; color:var(--el-text-color-secondary)">页面不存在</div>
    <el-button type="primary" style="margin-top:24px" @click="$router.push('/dashboard')">返回首页</el-button>
  </div>
</template>
