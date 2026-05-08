<template>
  <div v-loading="loading">
    <h2>服务日历 <el-tag type="info" size="small">巡检 + PM 计划</el-tag></h2>

    <!-- KPI 卡片 -->
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="4"><el-card><div class="kpi-label">待执行</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ kpiPending }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">已排程</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ kpiScheduled }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">已完成</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ kpiDone }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">已跳过</div><div class="kpi-value">{{ kpiSkipped }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">逾期</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ kpiOverdue }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">巡检 / PM</div><div class="kpi-value">{{ inspCount }} / {{ pmCount }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
    </el-row>

    <!-- 过滤栏 -->
    <el-card style="margin-bottom:16px">
      <div class="page-toolbar">
        <el-select v-model="filterEngineer" placeholder="工程师" clearable size="small" style="width:140px" @change="load">
          <el-option v-for="e in engineers" :key="e.id" :label="e.realName" :value="e.id" />
        </el-select>
        <el-select v-model="filterStatus" placeholder="状态" clearable multiple size="small" style="width:200px;margin-left:8px" @change="load">
          <el-option label="待执行" value="PENDING" />
          <el-option label="已排程" value="SCHEDULED" />
          <el-option label="已完成" value="DONE" />
          <el-option label="已跳过" value="SKIPPED" />
          <el-option label="已取消" value="CANCELLED" />
        </el-select>
        <div class="spacer"></div>
        <el-button @click="shift(-1)" size="small">← 上月</el-button>
        <span style="margin:0 14px; font-weight:600; font-size:16px">{{ year }} 年 {{ month }} 月</span>
        <el-button @click="shift(1)" size="small">下月 →</el-button>
        <el-button @click="goToday" size="small" type="primary">今天</el-button>
        <el-button-group size="small" style="margin-left:12px">
          <el-button :type="viewMode==='month'?'primary':''" @click="viewMode='month'">月</el-button>
          <el-button :type="viewMode==='week'?'primary':''" @click="viewMode='week'">周</el-button>
        </el-button-group>
      </div>
    </el-card>

    <!-- 批量操作 -->
    <div v-if="selectedIds.length > 0" class="batch-bar">
      <span>已选 {{ selectedIds.length }} 条</span>
      <el-button type="primary" size="small" @click="batchGenerate">批量生成任务</el-button>
      <el-button size="small" @click="selectedIds=[]">取消选择</el-button>
    </div>

    <!-- 日历 -->
    <el-card>
      <div class="cal-head">
        <div v-for="h in ['周一','周二','周三','周四','周五','周六','周日']" :key="h">{{ h }}</div>
      </div>
      <div class="cal-grid">
        <div v-for="(day, idx) in displayDays" :key="idx"
             :class="['cal-cell', day.other && 'other', day.today && 'today']"
             @click="showDayPlans(day)">
          <div class="date">{{ day.date.getDate() }}</div>
          <div v-if="day.plans.length > 0" class="plan-badge">{{ day.plans.length }}</div>
          <div v-for="p in day.plans.slice(0, 3)" :key="p.id"
               :class="['ev', p.planType === 'PM' ? 'pm' : 'insp', isOverdue(day.date, p) && 'overdue']"
               @click.stop="openPlanDetail(p, $event)">
            <div class="title">{{ p.planType === 'PM' ? 'PM' : '巡' }} · {{ p.customerName || '-' }}</div>
            <div class="sub">{{ p.scheduledEngineerName || '未派' }}</div>
          </div>
          <div v-if="day.plans.length > 3" class="more">+{{ day.plans.length - 3 }} 更多</div>
        </div>
      </div>
    </el-card>

    <!-- 计划详情弹窗 -->
    <el-popover v-model:visible="popoverVisible" :virtual-ref="popoverRef" trigger="click" placement="right" :width="360" virtual-triggering>
      <div v-if="selectedPlan">
        <h4 style="margin:0 0 8px">{{ selectedPlan.planType === 'PM' ? '年度 PM' : '巡检' }} #{{ selectedPlan.id }}</h4>
        <div class="pop-info"><strong>客户：</strong>{{ selectedPlan.customerName }}</div>
        <div class="pop-info"><strong>仪器：</strong>{{ selectedPlan.instrumentLabel }}</div>
        <div class="pop-info"><strong>合同：</strong>{{ selectedPlan.contractNo }}</div>
        <div class="pop-info"><strong>计划日期：</strong>{{ selectedPlan.plannedDate }}</div>
        <div class="pop-info"><strong>窗口：</strong>{{ selectedPlan.executionWindowStart }} ~ {{ selectedPlan.executionWindowEnd }}</div>
        <div class="pop-info"><strong>工程师：</strong>{{ selectedPlan.scheduledEngineerName || '未分配' }}</div>
        <div class="pop-info"><strong>状态：</strong><el-tag size="small" :type="statusType(selectedPlan.status)">{{ statusLabel(selectedPlan.status) }}</el-tag></div>
        <div v-if="selectedPlan.taskNo" class="pop-info"><strong>任务：</strong><el-tag size="small" type="success">{{ selectedPlan.taskNo }}</el-tag></div>
        <el-divider />
        <div v-if="selectedPlan.status === 'PENDING'" style="display:flex;flex-wrap:wrap;gap:8px">
          <el-select v-model="assignEngineerId" placeholder="分配工程师" size="small" style="width:160px" clearable>
            <el-option v-for="e in engineers" :key="e.id" :label="e.realName" :value="e.id" />
          </el-select>
          <el-button type="primary" size="small" @click="doAssign" :disabled="!assignEngineerId">分配</el-button>
          <el-button type="success" size="small" @click="doGenerateTask">生成任务</el-button>
          <el-button type="warning" size="small" @click="showReschedule = true">改期</el-button>
          <el-button type="danger" size="small" @click="doSkip">跳过</el-button>
        </div>
        <div v-else-if="selectedPlan.status === 'SCHEDULED'" style="color:var(--rms-c-text-weak)">任务已生成：{{ selectedPlan.taskNo }}</div>
        <div v-else style="color:var(--rms-c-text-weak)">状态：{{ statusLabel(selectedPlan.status) }}</div>
      </div>
    </el-popover>

    <!-- 改期弹窗 -->
    <el-dialog v-model="showReschedule" title="改期" width="400px">
      <el-form-item label="新日期">
        <el-date-picker v-model="rescheduleDate" type="date" value-format="YYYY-MM-DD"
          :disabled-date="rescheduleDisabledDate" style="width:100%" />
      </el-form-item>
      <template #footer>
        <el-button @click="showReschedule = false">取消</el-button>
        <el-button type="primary" @click="doReschedule" :disabled="!rescheduleDate">确认</el-button>
      </template>
    </el-dialog>

    <!-- 底部计划列表 -->
    <el-card style="margin-top:16px">
      <template #header><span>{{ year }}-{{ String(month).padStart(2, '0') }} 计划列表（{{ plans.length }} 条）</span></template>
      <el-table :data="plans" size="small" @selection-change="onSelectionChange" row-key="id">
        <el-table-column type="selection" width="40" />
        <el-table-column prop="plannedDate" label="日期" width="110" />
        <el-table-column label="类型" width="80">
          <template #default="{row}"><el-tag size="small" :type="row.planType === 'PM' ? 'success' : 'info'">{{ row.planType === 'PM' ? 'PM' : '巡检' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="contractNo" label="合同" width="140" />
        <el-table-column prop="customerName" label="客户" min-width="150" />
        <el-table-column prop="instrumentLabel" label="仪器" min-width="150" />
        <el-table-column prop="scheduledEngineerName" label="工程师" width="90">
          <template #default="{row}">{{ row.scheduledEngineerName || '未派' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{row}"><el-tag size="small" :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{row}">
            <el-button v-if="row.status==='PENDING'" type="primary" link size="small" @click.stop="quickGenerate(row)">生成任务</el-button>
            <span v-else-if="row.taskNo" style="font-size:12px;color:var(--rms-c-text-weak)">{{ row.taskNo }}</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api/http'

const now = new Date()
const year = ref(now.getFullYear())
const month = ref(now.getMonth() + 1)
const viewMode = ref('month')
const plans = ref([])
const allPlans = ref([]) // unfiltered for KPI
const loading = ref(false)
const engineers = ref([])
const filterEngineer = ref(null)
const filterStatus = ref([])

// KPI
const kpiPending = computed(() => allPlans.value.filter(p => p.status === 'PENDING').length)
const kpiScheduled = computed(() => allPlans.value.filter(p => p.status === 'SCHEDULED').length)
const kpiDone = computed(() => allPlans.value.filter(p => p.status === 'DONE').length)
const kpiSkipped = computed(() => allPlans.value.filter(p => p.status === 'SKIPPED').length)
const kpiOverdue = computed(() => {
  const today = new Date(); today.setHours(0,0,0,0)
  return allPlans.value.filter(p => new Date(p.plannedDate) < today && p.status === 'PENDING').length
})
const inspCount = computed(() => allPlans.value.filter(p => p.planType === 'INSPECTION').length)
const pmCount = computed(() => allPlans.value.filter(p => p.planType === 'PM').length)

// Status helpers
const statusLabel = s => ({ PENDING:'待执行', SCHEDULED:'已排程', DONE:'已完成', SKIPPED:'已跳过', CANCELLED:'已取消' }[s] || s)
const statusType = s => ({ PENDING:'warning', SCHEDULED:'info', DONE:'success', SKIPPED:'info', CANCELLED:'danger' }[s] || '')
const isOverdue = (date, p) => date.getTime() < new Date().setHours(0,0,0,0) && p.status === 'PENDING'

// Calendar grid
const displayDays = computed(() => {
  if (viewMode.value === 'week') {
    const today = new Date(); today.setHours(0,0,0,0)
    const dow = (today.getDay() + 6) % 7 // Mon=0
    const weekStart = new Date(today); weekStart.setDate(today.getDate() - dow)
    const arr = []
    for (let i = 0; i < 7; i++) {
      const d = new Date(weekStart); d.setDate(weekStart.getDate() + i)
      const key = d.toISOString().slice(0, 10)
      arr.push({ date: d, other: false, today: d.getTime() === today.getTime(), plans: plans.value.filter(p => p.plannedDate === key) })
    }
    return arr
  }
  // month view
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

// Navigation
const shift = (n) => { month.value += n; if (month.value > 12) { month.value = 1; year.value++ } if (month.value < 1) { month.value = 12; year.value-- } load() }
const goToday = () => { year.value = now.getFullYear(); month.value = now.getMonth() + 1; load() }

// Selection
const selectedIds = ref([])
const onSelectionChange = (rows) => { selectedIds.value = rows.map(r => r.id) }

// Popover
const popoverVisible = ref(false)
const popoverRef = ref(null)
const selectedPlan = ref(null)
const assignEngineerId = ref(null)
const showReschedule = ref(false)
const rescheduleDate = ref(null)

const openPlanDetail = (plan, event) => {
  selectedPlan.value = plan
  assignEngineerId.value = plan.scheduledEngineerId || null
  popoverRef.value = event.currentTarget
  popoverVisible.value = true
}

const showDayPlans = (day) => {
  if (day.plans.length === 1) {
    openPlanDetail(day.plans[0], { currentTarget: null })
    popoverVisible.value = false
  }
}

// Actions
const doAssign = async () => {
  await http.post(`/service-plans/${selectedPlan.value.id}/assign`, { engineerId: assignEngineerId.value })
  ElMessage.success('分配成功')
  popoverVisible.value = false
  load()
}

const doGenerateTask = async () => {
  const { taskId } = await http.post(`/service-plans/${selectedPlan.value.id}/generate-task`)
  ElMessage.success(`任务已生成: #${taskId}`)
  popoverVisible.value = false
  load()
}

const quickGenerate = async (row) => {
  await ElMessageBox.confirm(`确认为 ${row.customerName} 的 ${row.planType === 'PM' ? 'PM' : '巡检'} 生成任务？`, '确认')
  const { taskId } = await http.post(`/service-plans/${row.id}/generate-task`)
  ElMessage.success(`任务已生成: #${taskId}`)
  load()
}

const batchGenerate = async () => {
  await ElMessageBox.confirm(`确认为选中的 ${selectedIds.value.length} 条计划生成任务？`, '批量生成')
  const { taskIds } = await http.post('/service-plans/batch-generate-tasks', { ids: selectedIds.value })
  ElMessage.success(`已生成 ${taskIds.length} 个任务`)
  selectedIds.value = []
  load()
}

const doSkip = async () => {
  const { value: reason } = await ElMessageBox.prompt('请输入跳过原因', '跳过计划', { inputType: 'textarea' })
  await http.post(`/service-plans/${selectedPlan.value.id}/skip`, { reason })
  ElMessage.success('已跳过')
  popoverVisible.value = false
  load()
}

const rescheduleDisabledDate = (date) => {
  if (!selectedPlan.value) return true
  const start = new Date(selectedPlan.value.executionWindowStart)
  const end = new Date(selectedPlan.value.executionWindowEnd)
  return date < start || date > end
}

const doReschedule = async () => {
  await http.put(`/service-plans/${selectedPlan.value.id}/reschedule`, { plannedDate: rescheduleDate.value })
  ElMessage.success('改期成功')
  showReschedule.value = false
  rescheduleDate.value = null
  popoverVisible.value = false
  load()
}

// Load data
const load = async () => {
  loading.value = true
  try {
    const from = `${year.value}-${String(month.value).padStart(2, '0')}-01`
    const lastDay = new Date(year.value, month.value, 0).getDate()
    const to = `${year.value}-${String(month.value).padStart(2, '0')}-${lastDay}`
    const params = { from, to, page: 1, size: 200 }
    if (filterEngineer.value) params.engineerId = filterEngineer.value
    if (filterStatus.value.length > 0) params.status = filterStatus.value.join(',')
    const result = await http.get('/service-plans', { params })
    plans.value = result.list || result
    // Load all plans for KPI (no status filter)
    const allResult = await http.get('/service-plans', { params: { from, to, page: 1, size: 200 } })
    allPlans.value = allResult.list || allResult
  } finally { loading.value = false }
}

const loadEngineers = async () => {
  try {
    engineers.value = await http.get('/engineers')
  } catch { /* ignore */ }
}

onMounted(() => { load(); loadEngineers() })
</script>

<style scoped>
.kpi-row { margin-bottom: 16px; }
.kpi-sub { min-height: 14px; font-size: var(--rms-font-xs); color: var(--rms-c-text-weak); }
.batch-bar { display: flex; align-items: center; gap: 12px; padding: 10px 16px; margin-bottom: 12px; background: var(--rms-c-bg-blue); border-radius: 4px; font-size: 13px; }
.pop-info { margin-bottom: 6px; font-size: 13px; }
.pop-info strong { display: inline-block; width: 70px; }
.cal-head { display: grid; grid-template-columns: repeat(7, 1fr); gap: 4px; font-size: 12px; color: var(--rms-c-text-weak); text-align: center; margin-bottom: 4px; }
.cal-grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 4px; }
.cal-cell { position: relative; background: var(--rms-c-bg-card); border: 1px solid var(--rms-c-border); border-radius: 3px; min-height: 100px; padding: 6px; font-size: 12px; cursor: pointer; transition: border-color 0.2s; }
.cal-cell:hover { border-color: var(--rms-c-primary); }
.cal-cell.other { background: var(--rms-c-bg); color: var(--rms-c-text-placeholder); }
.cal-cell.today { background: var(--rms-c-active-bg); border-color: var(--rms-c-primary); }
.cal-cell .date { font-weight: 600; font-size: 13px; margin-bottom: 4px; }
.cal-cell .plan-badge { position: absolute; top: 4px; right: 6px; background: var(--rms-c-primary); color: #fff; border-radius: 10px; min-width: 18px; height: 18px; line-height: 18px; text-align: center; font-size: 10px; font-weight: 600; }
.cal-cell .ev { padding: 3px 5px; border-radius: 2px; margin-bottom: 2px; font-size: 11px; background: var(--rms-c-bg-blue); color: var(--rms-c-primary); cursor: pointer; }
.cal-cell .ev.pm { background: var(--rms-c-bg-green); color: var(--rms-c-success); }
.cal-cell .ev.overdue { background: var(--rms-c-bg-red); color: var(--rms-c-danger); }
.cal-cell .ev .title { font-weight: 500; }
.cal-cell .ev .sub { opacity: 0.8; }
.cal-cell .more { font-size: 11px; color: var(--rms-c-text-weak); text-align: center; margin-top: 2px; }
</style>
