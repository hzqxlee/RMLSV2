<template>
  <div v-loading="loading">
    <h2>服务日历 <el-tag type="info" size="small">巡检 + PM 计划（含工程师）</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">本月任务</div><div class="kpi-value">{{ plans.length }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">巡检</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ inspCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">PM</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ pmCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">超期/待执行</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ overdueCount }}</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <el-button @click="shift(-1)" size="small">← 上月</el-button>
        <span style="margin:0 14px; font-weight:600; font-size:16px">{{ year }} 年 {{ month }} 月</span>
        <el-button @click="shift(1)" size="small">下月 →</el-button>
        <el-button @click="goToday" size="small" type="primary">今天</el-button>
        <div class="spacer"></div>
        <el-tag type="info" size="small">巡检</el-tag>
        <el-tag type="success" size="small">PM</el-tag>
        <el-tag type="danger" size="small">超期</el-tag>
      </div>

      <div class="cal-head">
        <div v-for="h in ['周一','周二','周三','周四','周五','周六','周日']" :key="h">{{ h }}</div>
      </div>
      <div class="cal-grid">
        <div v-for="(day, idx) in days" :key="idx" :class="['cal-cell', day.other && 'other', day.today && 'today']">
          <div class="date">{{ day.date.getDate() }}</div>
          <div v-for="p in day.plans" :key="p.id" :class="['ev', p.planType === 'PM' ? 'pm' : 'insp', isPast(day.date) && p.status==='PENDING' && 'overdue']">
            <div class="title">{{ p.planType === 'PM' ? 'PM' : '巡' }} · {{ p.customerName || p.contractNo }}</div>
            <div class="sub">👷 {{ p.scheduledEngineerName || '未派' }}</div>
            <div class="sub">{{ p.instrumentLabel }}</div>
          </div>
        </div>
      </div>
    </el-card>
    <el-card style="margin-top:16px">
      <template #header><span>{{ year }}-{{ String(month).padStart(2, '0') }} 计划列表</span></template>
      <el-table :data="plans" size="small">
        <el-table-column prop="plannedDate" label="日期" width="120" />
        <el-table-column label="类型" width="90">
          <template #default="{row}"><el-tag size="small" :type="row.planType === 'PM' ? 'success' : 'info'">{{ row.planType === 'PM' ? '年度 PM' : '巡检' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="contractNo" label="合同" width="140" />
        <el-table-column prop="customerName" label="客户" min-width="180" />
        <el-table-column prop="instrumentLabel" label="仪器" />
        <el-table-column prop="scheduledEngineerName" label="工程师" width="100" />
        <el-table-column label="状态" width="100">
          <template #default="{row}"><el-tag size="small" :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag></template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import http from '../api/http'
const now = new Date()
const year = ref(now.getFullYear()); const month = ref(now.getMonth() + 1)
const plans = ref([]); const loading = ref(false)
const inspCount = computed(() => plans.value.filter(p => p.planType === 'INSPECTION').length)
const pmCount = computed(() => plans.value.filter(p => p.planType === 'PM').length)
const overdueCount = computed(() => { const today = new Date(); today.setHours(0,0,0,0); return plans.value.filter(p => new Date(p.plannedDate) < today && p.status === 'PENDING').length })
const statusLabel = s => ({ PENDING: '待执行', SCHEDULED: '已排', DONE: '已完成', SKIPPED: '已跳过', CANCELLED: '已取消' }[s] || s)
const statusType = s => ({ PENDING: 'warning', SCHEDULED: 'info', DONE: 'success', SKIPPED: 'info', CANCELLED: 'danger' }[s] || '')
const isPast = d => d.getTime() < new Date().setHours(0,0,0,0)
const shift = (n) => { month.value += n; if (month.value > 12) { month.value = 1; year.value++ } if (month.value < 1) { month.value = 12; year.value-- } load() }
const goToday = () => { year.value = now.getFullYear(); month.value = now.getMonth() + 1; load() }
const days = computed(() => {
  const first = new Date(year.value, month.value - 1, 1)
  const last = new Date(year.value, month.value, 0)
  const offset = (first.getDay() + 6) % 7
  const total = Math.ceil((offset + last.getDate()) / 7) * 7
  const arr = []; const today = new Date(); today.setHours(0,0,0,0)
  for (let i = 0; i < total; i++) {
    const d = new Date(year.value, month.value - 1, i - offset + 1)
    const key = d.toISOString().slice(0, 10)
    arr.push({ date: d, other: d.getMonth() !== month.value - 1, today: d.getTime() === today.getTime(), plans: plans.value.filter(p => p.plannedDate === key) })
  }
  return arr
})
const load = async () => {
  loading.value = true
  try {
    const from = `${year.value}-${String(month.value).padStart(2, '0')}-01`
    const last = new Date(year.value, month.value, 0).getDate()
    const to = `${year.value}-${String(month.value).padStart(2, '0')}-${last}`
    plans.value = await http.get('/service-plans', { params: { from, to } })
  } finally { loading.value = false }
}
onMounted(load)
</script>
<style>
.cal-head { display: grid; grid-template-columns: repeat(7, 1fr); gap: 4px; font-size: 12px; color: var(--rms-c-text-weak); text-align: center; margin-bottom: 4px; }
.cal-grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 4px; }
.cal-cell { background: var(--rms-c-bg-card); border: 1px solid var(--rms-c-border); border-radius: 3px; min-height: 100px; padding: 6px; font-size: 12px; }
.cal-cell.other { background: var(--rms-c-bg); color: var(--rms-c-text-placeholder); }
.cal-cell.today { background: var(--rms-c-active-bg); border-color: var(--rms-c-primary); }
.cal-cell .date { font-weight: 600; font-size: 13px; margin-bottom: 4px; }
.cal-cell .ev { padding: 3px 5px; border-radius: 2px; margin-bottom: 2px; font-size: 11px; background: var(--rms-c-bg-blue); color: var(--rms-c-primary); }
.cal-cell .ev.pm { background: var(--rms-c-bg-green); color: var(--rms-c-success); }
.cal-cell .ev.overdue { background: var(--rms-c-bg-red); color: var(--rms-c-danger); }
.cal-cell .ev .title { font-weight: 500; }
.cal-cell .ev .sub { opacity: 0.8; }
</style>
