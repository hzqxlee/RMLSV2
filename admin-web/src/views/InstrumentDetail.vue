<template>
  <div v-loading="loading">
    <div style="display:flex; align-items:center; gap:12px; margin-bottom:10px">
      <el-button @click="$router.back()">← 返回</el-button>
      <h2 style="margin:0" v-if="inst">{{ inst.brand }} {{ inst.model }}</h2>
    </div>
    <el-card v-if="inst">
      <el-descriptions :column="3" border>
        <el-descriptions-item label="二维码">{{ inst.qrCode }}</el-descriptions-item>
        <el-descriptions-item label="序列号">{{ inst.serialNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="资产编号">{{ inst.assetNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="类别">{{ inst.category }}</el-descriptions-item>
        <el-descriptions-item label="健康度">
          <el-tag :type="inst.healthScore >= 80 ? 'success' : (inst.healthScore >= 60 ? 'warning' : 'danger')">{{ inst.healthScore }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="二维码贴码">
          <el-tag :type="inst.qrPrinted === 1 ? 'success' : 'warning'" size="small">{{ inst.qrPrinted === 1 ? '已贴' : '未贴' }}</el-tag>
        </el-descriptions-item>
      </el-descriptions>

      <el-divider />
      <h3>维修履历</h3>
      <el-table :data="tasks" size="small">
        <el-table-column prop="taskNo" label="任务号" width="120" />
        <el-table-column prop="taskType" label="类型" width="90" />
        <el-table-column prop="faultDesc" label="描述" show-overflow-tooltip />
        <el-table-column prop="primaryEngineerName" label="工程师" width="100" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="createdAt" label="时间" width="170" />
        <el-table-column label="操作" width="80">
          <template #default="{row}">
            <el-button size="small" link type="primary" @click="$router.push(`/tasks/${row.id}`)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import http from '../api/http'
const route = useRoute()
const inst = ref(null); const tasks = ref([]); const loading = ref(false)
onMounted(async () => {
  loading.value = true
  try {
    inst.value = await http.get(`/instruments/${route.params.id}`)
    const t = await http.get('/tasks', { params: { size: 50 } })
    tasks.value = t.list.filter(x => x.instrumentId === Number(route.params.id))
  } finally { loading.value = false }
})
</script>
