<template>
  <div v-loading="loading">
    <h2>维保客户 <el-tag type="info" size="small">仅显示有效 AMC 合同客户</el-tag></h2>

    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">维保客户</div><div class="kpi-value">{{ rows.length }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">维保仪器总数</div><div class="kpi-value">{{ totalInstruments }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">即将到期（60天内）</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ soonExpire }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">亏损合同</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ lossCount }}</div></el-card></el-col>
    </el-row>

    <el-card>
      <el-table :data="rows" size="small" @row-click="goto" style="cursor:pointer">
        <el-table-column prop="customerName" label="客户名" min-width="180" />
        <el-table-column prop="contractNo" label="合同号" width="140" />
        <el-table-column label="合同到期" width="180">
          <template #default="{row}">
            {{ row.endDate }}
            <el-tag size="small" :type="row.daysLeft <= 60 ? 'danger' : (row.daysLeft <= 180 ? 'warning' : 'success')" style="margin-left:4px">剩 {{ row.daysLeft }} 天</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="instrumentCount" label="仪器" width="70" align="center" />
        <el-table-column label="本年度巡检" width="140">
          <template #default="{row}">
            <div style="display:flex; align-items:center; gap:6px">
              <el-progress :percentage="Math.min(100, row.inspDone / Math.max(1, row.inspPlan) * 100)" :show-text="false" style="flex:1" />
              <span style="font-size:12px; white-space:nowrap">{{ row.inspDone }}/{{ row.inspPlan }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="本年度 PM" width="120">
          <template #default="{row}">
            <div style="display:flex; align-items:center; gap:6px">
              <el-progress :percentage="Math.min(100, row.pmDone / Math.max(1, row.pmPlan) * 100)" :show-text="false" status="success" style="flex:1" />
              <span style="font-size:12px; white-space:nowrap">{{ row.pmDone }}/{{ row.pmPlan }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="近3月维修" width="100" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="row.recentRepairs >= 6 ? 'danger' : (row.recentRepairs >= 3 ? 'warning' : 'success')">{{ row.recentRepairs }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="合同 / 已发生" width="200">
          <template #default="{row}">
            <div style="font-size:12px; color: var(--rms-c-text-sub)">¥{{ fmt10k(row.costNow) }} / ¥{{ fmt10k(row.amount) }}</div>
            <div style="display:flex; align-items:center; gap:6px; margin-top:2px">
              <el-progress :percentage="Math.min(100, row.costPct)" :show-text="false" :color="row.costPct >= 85 ? 'var(--rms-c-danger)' : (row.costPct >= 65 ? 'var(--rms-c-warning)' : 'var(--rms-c-success)')" style="flex:1" />
              <span style="font-size:11px; width:40px">{{ Number(row.costPct).toFixed(0) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="AI 预测毛利" width="130" align="center">
          <template #default="{row}">
            <div :style="{color: row.forecastPct < 0 ? 'var(--rms-c-danger)' : (row.forecastPct < 10 ? 'var(--rms-c-warning)' : 'var(--rms-c-success)'), fontWeight: 600, fontSize: '14px'}">
              {{ Number(row.forecastPct).toFixed(1) }}%
            </div>
            <div style="font-size:11px; color:var(--rms-c-text-weak)">¥ {{ fmt10k(row.forecastProfit) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="健康度" width="80" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="row.healthAvg >= 80 ? 'success' : (row.healthAvg >= 60 ? 'warning' : 'danger')">{{ row.healthAvg }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card style="margin-top:16px">
      <template #header><span>🤖 AI 维保风险提示</span></template>
      <div v-for="(r, i) in warnings" :key="i" class="warn-item">
        <el-tag size="small" :type="r.level">{{ r.prefix }}</el-tag>
        <span style="margin-left:8px">{{ r.text }}</span>
      </div>
    </el-card>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import http from '../api/http'
const router = useRouter()
const rows = ref([]); const loading = ref(false)
const totalInstruments = computed(() => rows.value.reduce((s, r) => s + (r.instrumentCount || 0), 0))
const soonExpire = computed(() => rows.value.filter(r => r.daysLeft <= 60).length)
const lossCount = computed(() => rows.value.filter(r => Number(r.forecastPct) < 0).length)
const fmt10k = v => (Number(v || 0) / 10000).toFixed(1) + '万'
const warnings = computed(() => {
  const list = []
  rows.value.forEach(r => {
    if (Number(r.forecastPct) < 0) list.push({ level: 'danger', prefix: '🔴 亏损预警', text: `${r.customerName} 预计年末毛利 ${Number(r.forecastPct).toFixed(1)}%，建议续签涨价` })
    if (r.daysLeft <= 60 && r.daysLeft > 0) list.push({ level: 'warning', prefix: '🟡 即将到期', text: `${r.customerName} 合同剩 ${r.daysLeft} 天，建议启动续签` })
    if (Number(r.costPct) >= 85 && Number(r.forecastPct) > 0) list.push({ level: 'warning', prefix: '🟡 成本偏高', text: `${r.customerName} 已发生成本 ${Number(r.costPct).toFixed(0)}%，需控制后续支出` })
  })
  if (!list.length) list.push({ level: 'success', prefix: '✓ 全部正常', text: '所有维保合同履约与成本正常' })
  return list
})
const goto = (row) => router.push(`/amc-customers/${row.customerId}`)
onMounted(async () => {
  loading.value = true
  try { rows.value = await http.get('/amc-customers') } finally { loading.value = false }
})
</script>
<style>
.warn-item { padding: 8px 0; border-bottom: 1px dashed var(--rms-c-border); font-size: 13px; }
.warn-item:last-child { border-bottom: 0; }
</style>
