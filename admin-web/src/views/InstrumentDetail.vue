<template>
  <div v-loading="loading">
    <div style="display:flex; align-items:center; gap:12px; margin-bottom:10px">
      <el-button @click="$router.back()"><el-icon><ArrowLeft /></el-icon> 返回</el-button>
      <h2 style="margin:0" v-if="inst">{{ inst.brand }} {{ inst.model }} <el-tag type="info" size="small">仪器详情</el-tag></h2>
    </div>

    <!-- KPI 卡片 -->
    <el-row :gutter="16" class="kpi-row" v-if="inst">
      <el-col :span="6"><el-card><div class="kpi-label">历史总成本</div><div class="kpi-value" style="color:var(--rms-c-danger)">¥{{ fmtMoney(totalCost) }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">任务总数</div><div class="kpi-value">{{ tasks.length }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">平均单次成本</div><div class="kpi-value">¥{{ fmtMoney(avgCost) }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">覆盖状态</div><div class="kpi-value" :style="{color: coverageColor}">{{ coverageLabel }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
    </el-row>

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
      <el-table :data="tasks" size="small" class="el-table--clickable" @row-click="row => $router.push(`/tasks/${row.id}`)">
        <el-table-column prop="taskNo" label="任务号" width="120" />
        <el-table-column label="类型" width="80">
          <template #default="{row}"><el-tag size="small">{{ taskTypeLabel(row.taskType) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="faultDesc" label="描述" show-overflow-tooltip />
        <el-table-column prop="primaryEngineerName" label="工程师" width="100" />
        <el-table-column label="状态" width="90">
          <template #default="{row}"><el-tag size="small" :type="taskStatusType(row.status)">{{ taskStatusLabel(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="成本" width="100" align="right">
          <template #default="{row}">¥{{ fmtMoney(row.totalCost) }}</template>
        </el-table-column>
        <el-table-column prop="createdAt" label="时间" width="170" />
      </el-table>
    </el-card>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import http from '../api/http'
import { taskStatusLabel, taskStatusType, taskTypeLabel } from '../constants/status'

const route = useRoute()
const inst = ref(null); const tasks = ref([]); const loading = ref(false)

const totalCost = computed(() => tasks.value.reduce((s, t) => s + Number(t.totalCost || 0), 0))
const avgCost = computed(() => tasks.value.length > 0 ? totalCost.value / tasks.value.length : 0)
const fmtMoney = v => Number(v || 0).toFixed(2)

const coverageLabel = computed(() => {
  const s = inst.value?.coverageStatus
  return ({ AMC: 'AMC 在保', WARRANTY: '维修质保', EXPIRED: '已过保' }[s] || '未知')
})
const coverageColor = computed(() => {
  const s = inst.value?.coverageStatus
  return ({ AMC: 'var(--rms-c-success)', WARRANTY: 'var(--rms-c-primary)', EXPIRED: 'var(--rms-c-warning)' }[s] || 'var(--rms-c-text-weak)')
})

onMounted(async () => {
  loading.value = true
  try {
    const id = route.params.id
    inst.value = await http.get(`/instruments/${id}`)
    const t = await http.get('/tasks', { params: { instrumentId: id, size: 100 } })
    tasks.value = t.list || []
  } finally { loading.value = false }
})
</script>
