<template>
  <div v-loading="loading">
    <h2>服务日历 <el-tag type="info" size="small">计划 + 任务</el-tag></h2>

    <el-row :gutter="16" class="kpi-row">
      <el-col :span="4"><el-card><div class="kpi-label">当月任务</div><div class="kpi-value">{{ tasks.length }}</div><div class="kpi-sub">报修/巡检/PM/搬迁</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">待处理任务</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ activeTaskCount }}</div><div class="kpi-sub">未关闭</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">服务计划</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ plans.length }}</div><div class="kpi-sub">巡检/PM</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">已完成</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ doneCount }}</div><div class="kpi-sub">任务 + 计划</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">逾期</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ overdueCount }}</div><div class="kpi-sub">未执行</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">巡检 / PM</div><div class="kpi-value">{{ inspectionCount }} / {{ pmCount }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
    </el-row>

    <el-card style="margin-bottom:16px">
      <div class="page-toolbar">
        <el-select v-model="filterEngineer" placeholder="工程师" clearable size="small" style="width:150px" @change="load">
          <el-option v-for="e in engineers" :key="e.id" :label="e.realName" :value="e.id" />
        </el-select>
        <el-radio-group v-model="sourceFilter" size="small">
          <el-radio-button value="all">全部</el-radio-button>
          <el-radio-button value="task">只看任务</el-radio-button>
          <el-radio-button value="plan">只看计划</el-radio-button>
        </el-radio-group>
        <div class="spacer"></div>
        <el-button @click="shift(-1)" size="small">← 上月</el-button>
        <span class="month-title">{{ year }} 年 {{ month }} 月</span>
        <el-button @click="shift(1)" size="small">下月 →</el-button>
        <el-button @click="goToday" size="small" type="primary">今天</el-button>
        <el-button type="primary" size="small" @click="openCreate()"><el-icon><Plus /></el-icon>新建报修</el-button>
      </div>
    </el-card>

    <div v-if="selectedPlanIds.length > 0" class="batch-bar">
      <span>已选 {{ selectedPlanIds.length }} 条计划</span>
      <el-button type="primary" size="small" @click="batchGenerate">批量生成任务</el-button>
      <el-button size="small" @click="selectedPlanIds=[]">取消选择</el-button>
    </div>

    <el-card>
      <div class="cal-head">
        <div v-for="h in ['周一','周二','周三','周四','周五','周六','周日']" :key="h">{{ h }}</div>
      </div>
      <div class="cal-grid">
        <div v-for="(day, idx) in displayDays" :key="idx"
             :class="['cal-cell', day.other && 'other', day.today && 'today', day.events.length && 'has-events']"
             @click="openDayDialog(day)">
          <div class="date-row">
            <span class="date">{{ day.date.getDate() }}</span>
            <button class="day-add" type="button" @click.stop="openCreate(day.key)">+</button>
          </div>
          <div v-if="day.events.length > 0" class="plan-badge">{{ day.events.length }}</div>
          <div v-for="ev in day.events.slice(0, 5)" :key="ev.key"
               :class="['ev', ev.kind, ev.typeClass, ev.statusClass, ev.overdue && 'overdue']"
               @click.stop="openEvent(ev, $event)">
            <div class="title">{{ ev.title }}</div>
            <div class="sub">{{ ev.sub }}</div>
          </div>
          <div v-if="day.events.length > 5" class="more" @click.stop="openDayDialog(day)">+{{ day.events.length - 5 }} 更多</div>
        </div>
      </div>
    </el-card>

    <el-dialog
      v-model="dayDialogVisible"
      :title="selectedDay ? `${selectedDay.key} 服务安排（${selectedDay.events.length}）` : '服务安排'"
      width="760px"
      class="day-dialog"
    >
      <div v-if="selectedDay" class="day-event-list">
        <div
          v-for="ev in selectedDay.events"
          :key="ev.key"
          :class="['day-event', ev.kind, ev.typeClass, ev.statusClass, ev.overdue && 'overdue']"
          @click="openDayEvent(ev)"
        >
          <div class="day-event-main">
            <div class="day-event-title">
              <el-tag size="small" :type="ev.kind === 'task' ? 'primary' : 'info'">{{ ev.kind === 'task' ? '任务' : '计划' }}</el-tag>
              <el-tag size="small" :type="typeTag(ev.type)">{{ ev.typeLabel }}</el-tag>
              <span class="event-name">{{ ev.title }}</span>
            </div>
            <div class="day-event-sub">
              <span>{{ ev.instrumentLabel }}</span>
              <span>{{ ev.engineerName }}</span>
              <el-tag size="small" :type="ev.statusType">{{ ev.statusLabel }}</el-tag>
            </div>
          </div>
          <div class="day-event-actions" @click.stop>
            <el-button v-if="ev.kind === 'task'" size="small" type="primary" link @click="router.push(`/tasks/${ev.id}`)">详情</el-button>
            <el-button v-else-if="ev.raw.status === 'PENDING'" size="small" type="primary" link @click="quickGenerate(ev.raw)">生成任务</el-button>
            <span v-else-if="ev.raw.taskNo" class="task-no">{{ ev.raw.taskNo }}</span>
          </div>
        </div>
      </div>
    </el-dialog>

    <el-popover v-model:visible="popoverVisible" :virtual-ref="popoverRef" trigger="click" placement="right" :width="360" virtual-triggering>
      <div v-if="selectedPlan">
        <h4 style="margin:0 0 8px">{{ selectedPlan.planType === 'PM' ? '年度 PM' : '巡检' }} #{{ selectedPlan.id }}</h4>
        <div class="pop-info"><strong>客户：</strong>{{ selectedPlan.customerName }}</div>
        <div class="pop-info"><strong>仪器：</strong>{{ selectedPlan.instrumentLabel }}</div>
        <div class="pop-info"><strong>合同：</strong>{{ selectedPlan.contractNo }}</div>
        <div class="pop-info"><strong>计划日期：</strong>{{ selectedPlan.plannedDate }}</div>
        <div class="pop-info"><strong>窗口：</strong>{{ selectedPlan.executionWindowStart }} ~ {{ selectedPlan.executionWindowEnd }}</div>
        <div class="pop-info"><strong>工程师：</strong>{{ selectedPlan.scheduledEngineerName || '未分配' }}</div>
        <div class="pop-info"><strong>状态：</strong><el-tag size="small" :type="planStatusType(selectedPlan.status)">{{ planStatusLabel(selectedPlan.status) }}</el-tag></div>
        <div v-if="selectedPlan.taskNo" class="pop-info"><strong>任务：</strong><el-tag size="small" type="success">{{ selectedPlan.taskNo }}</el-tag></div>
        <el-divider />
        <div v-if="selectedPlan.status === 'PENDING'" class="plan-actions">
          <el-select v-model="assignEngineerId" placeholder="分配工程师" size="small" style="width:160px" clearable>
            <el-option v-for="e in engineers" :key="e.id" :label="e.realName" :value="e.id" />
          </el-select>
          <el-button type="primary" size="small" @click="doAssign" :disabled="!assignEngineerId">分配</el-button>
          <el-button type="success" size="small" @click="doGenerateTask">生成任务</el-button>
          <el-button type="warning" size="small" @click="showReschedule = true">改期</el-button>
          <el-button type="danger" size="small" @click="doSkip">跳过</el-button>
        </div>
        <div v-else-if="selectedPlan.status === 'SCHEDULED'" style="color:var(--rms-c-text-weak)">任务已生成：{{ selectedPlan.taskNo }}</div>
        <div v-else style="color:var(--rms-c-text-weak)">状态：{{ planStatusLabel(selectedPlan.status) }}</div>
      </div>
    </el-popover>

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

    <el-dialog v-model="createVisible" title="新建报修" width="640px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="90px">
        <el-form-item label="安排时间">
          <el-date-picker v-model="form.expectedArriveAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width:100%" />
        </el-form-item>
        <el-form-item label="客户" prop="customerId">
          <el-select v-model="form.customerId" placeholder="选择客户" filterable style="width:100%" @change="onCustomerChange">
            <el-option v-for="c in customers" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="仪器" prop="instrumentId">
          <el-select v-model="form.instrumentId" placeholder="选择仪器" :disabled="!form.customerId" filterable clearable style="width:100%" @change="onInstrumentChange">
            <el-option v-for="i in customerInstruments" :key="i.id" :value="i.id"
              :label="i.brand + ' ' + i.model + (i.serialNo ? ' · SN ' + i.serialNo : '')" />
          </el-select>
          <div v-if="form.customerId && !customerInstruments.length" class="form-hint warning">该客户名下无建档仪器，请先到「仪器管理」新增</div>
          <div v-if="coverage" class="coverage-hint"
            :style="{background: coverage.covered ? 'var(--rms-c-active-bg)' : 'var(--rms-c-bg-red)', color: coverage.covered ? 'var(--rms-c-primary)' : 'var(--rms-c-danger)'}">
            <el-tag size="small" :type="coverage.type === 'AMC' ? 'success' : (coverage.type === 'WARRANTY' ? 'warning' : 'info')" style="margin-right:6px">
              {{ coverage.type === 'AMC' ? 'AMC 合同内' : (coverage.type === 'WARRANTY' ? '维修质保期内' : '无覆盖') }}
            </el-tag>
            {{ coverage.description }}
          </div>
        </el-form-item>
        <el-form-item label="故障描述" prop="faultDesc">
          <el-input v-model="form.faultDesc" type="textarea" :rows="3" placeholder="简要描述故障现象，如：开机报 Err 23，点火不成功" />
        </el-form-item>
        <el-form-item label="紧急度">
          <el-radio-group v-model="form.priority">
            <el-radio value="NORMAL">普通</el-radio>
            <el-radio value="URGENT">紧急</el-radio>
            <el-radio value="CRITICAL">重大</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="计费方式">
          <el-radio-group v-model="form.isFree">
            <el-radio :value="1" :disabled="!coverage?.covered">合同内免费</el-radio>
            <el-radio :value="0">客户自费</el-radio>
          </el-radio-group>
          <div v-if="!coverage?.covered && form.instrumentId" class="form-hint">未覆盖的仪器默认客户自费；如需转为合同内，请先到「合同管理」新建维修合同</div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">创建报修</el-button>
      </template>
    </el-dialog>

    <el-card style="margin-top:16px">
      <template #header><span>{{ year }}-{{ String(month).padStart(2, '0') }} 服务清单（{{ filteredEvents.length }} 条）</span></template>
      <el-table :data="filteredEvents" size="small" row-key="key" @selection-change="onSelectionChange" class="el-table--clickable">
        <el-table-column type="selection" width="40" :selectable="row => row.kind === 'plan' && row.raw.status === 'PENDING'" />
        <el-table-column prop="date" label="日期" width="110" />
        <el-table-column label="来源" width="80">
          <template #default="{row}"><el-tag size="small" :type="row.kind === 'task' ? 'primary' : 'info'">{{ row.kind === 'task' ? '任务' : '计划' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{row}"><el-tag size="small" :type="typeTag(row.type)">{{ row.typeLabel }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="customerName" label="客户" min-width="150" />
        <el-table-column prop="instrumentLabel" label="仪器" min-width="150" />
        <el-table-column prop="engineerName" label="工程师" width="100" />
        <el-table-column label="状态" width="100">
          <template #default="{row}"><el-tag size="small" :type="row.statusType">{{ row.statusLabel }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{row}">
            <el-button v-if="row.kind === 'task'" type="primary" link size="small" @click.stop="$router.push(`/tasks/${row.id}`)">详情</el-button>
            <el-button v-else-if="row.raw.status === 'PENDING'" type="primary" link size="small" @click.stop="quickGenerate(row.raw)">生成任务</el-button>
            <span v-else-if="row.raw.taskNo" class="task-no">{{ row.raw.taskNo }}</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import http from '../api/http'
import { planStatusLabel, planStatusType, taskStatusLabel, taskStatusType, taskTypeLabel } from '../constants/status'

const router = useRouter()
const route = useRoute()
const now = new Date()
const year = ref(now.getFullYear())
const month = ref(now.getMonth() + 1)
const plans = ref([])
const tasks = ref([])
const loading = ref(false)
const engineers = ref([])
const customers = ref([])
const filterEngineer = ref(null)
const sourceFilter = ref('all')

const doneTaskStatuses = new Set(['DONE', 'VERIFIED', 'CLOSED', 'CANCELLED'])
const activeTaskCount = computed(() => tasks.value.filter(t => !doneTaskStatuses.has(t.status)).length)
const doneCount = computed(() => tasks.value.filter(t => ['DONE', 'VERIFIED', 'CLOSED'].includes(t.status)).length + plans.value.filter(p => p.status === 'DONE').length)
const inspectionCount = computed(() => filteredEvents.value.filter(e => e.type === 'INSPECTION').length)
const pmCount = computed(() => filteredEvents.value.filter(e => e.type === 'PM').length)
const overdueCount = computed(() => {
  const today = localDateKey(new Date())
  return filteredEvents.value.filter(e => e.date < today && e.overdue).length
})

const typeTag = t => ({ REPAIR: 'danger', INSPECTION: 'info', PM: 'success', RELOCATION: 'warning' }[t] || '')
const classToken = v => String(v || '').toLowerCase().replace(/_/g, '-')

const localDateKey = (date) => {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

const taskDate = (task) => (task.expectedArriveAt || task.createdAt || '').slice(0, 10)
const taskTime = (task) => {
  const raw = task.expectedArriveAt || task.createdAt || ''
  return raw.length >= 16 ? raw.slice(11, 16) : ''
}
const defaultDateTime = (dateKey = localDateKey(new Date())) => `${dateKey}T09:00:00`

const planEvents = computed(() => plans.value.map(p => ({
  key: `plan-${p.id}`,
  kind: 'plan',
  id: p.id,
  date: p.plannedDate,
  type: p.planType,
  typeLabel: p.planType === 'PM' ? 'PM' : '巡检',
  typeClass: p.planType === 'PM' ? 'pm' : 'inspection',
  statusClass: `plan-status-${classToken(p.status)}`,
  title: `${p.planType === 'PM' ? 'PM' : '巡检'} · ${p.customerName || '-'}`,
  sub: p.scheduledEngineerName || '未派',
  customerName: p.customerName || '—',
  instrumentLabel: p.instrumentLabel || '—',
  engineerName: p.scheduledEngineerName || '未派',
  statusLabel: planStatusLabel(p.status),
  statusType: planStatusType(p.status),
  overdue: p.status === 'PENDING' && p.plannedDate < localDateKey(new Date()),
  raw: p,
})))

const taskEvents = computed(() => tasks.value.map(t => ({
  key: `task-${t.id}`,
  kind: 'task',
  id: t.id,
  date: taskDate(t),
  type: t.taskType,
  typeLabel: taskTypeLabel(t.taskType),
  typeClass: `task-${(t.taskType || '').toLowerCase()}`,
  statusClass: `task-status-${classToken(t.status)}`,
  title: `${taskTypeLabel(t.taskType)} · ${t.customerName || '-'}`,
  sub: `${taskTime(t) || '全天'} · ${t.primaryEngineerName || '未派'} · ${taskStatusLabel(t.status)}`,
  customerName: t.customerName || '—',
  instrumentLabel: t.instrumentLabel || '—',
  engineerName: t.primaryEngineerName || '未派',
  statusLabel: taskStatusLabel(t.status),
  statusType: taskStatusType(t.status),
  overdue: !doneTaskStatuses.has(t.status) && taskDate(t) < localDateKey(new Date()),
  raw: t,
})).filter(e => e.date))

const filteredEvents = computed(() => {
  const items = [
    ...(sourceFilter.value !== 'task' ? planEvents.value : []),
    ...(sourceFilter.value !== 'plan' ? taskEvents.value : []),
  ]
  return items.sort((a, b) => a.date.localeCompare(b.date) || (a.kind === b.kind ? 0 : a.kind === 'task' ? -1 : 1))
})

const displayDays = computed(() => {
  const first = new Date(year.value, month.value - 1, 1)
  const last = new Date(year.value, month.value, 0)
  const offset = (first.getDay() + 6) % 7
  const total = Math.ceil((offset + last.getDate()) / 7) * 7
  const todayKey = localDateKey(new Date())
  const arr = []
  for (let i = 0; i < total; i++) {
    const d = new Date(year.value, month.value - 1, i - offset + 1)
    const key = localDateKey(d)
    arr.push({
      key,
      date: d,
      other: d.getMonth() !== month.value - 1,
      today: key === todayKey,
      events: filteredEvents.value.filter(e => e.date === key),
    })
  }
  return arr
})

const shift = (n) => {
  month.value += n
  if (month.value > 12) { month.value = 1; year.value++ }
  if (month.value < 1) { month.value = 12; year.value-- }
  load()
}
const goToday = () => { year.value = now.getFullYear(); month.value = now.getMonth() + 1; load() }

const selectedPlanIds = ref([])
const onSelectionChange = (rows) => { selectedPlanIds.value = rows.filter(r => r.kind === 'plan').map(r => r.id) }

const dayDialogVisible = ref(false)
const selectedDay = ref(null)
const popoverVisible = ref(false)
const popoverRef = ref(null)
const selectedPlan = ref(null)
const assignEngineerId = ref(null)
const showReschedule = ref(false)
const rescheduleDate = ref(null)

const openEvent = (eventItem, event) => {
  if (eventItem.kind === 'task') {
    router.push(`/tasks/${eventItem.id}`)
    return
  }
  selectedPlan.value = eventItem.raw
  assignEngineerId.value = eventItem.raw.scheduledEngineerId || null
  popoverRef.value = event.currentTarget
  popoverVisible.value = true
}

const openDayDialog = (day) => {
  if (!day.events.length) return
  selectedDay.value = day
  dayDialogVisible.value = true
}

const openDayEvent = (eventItem) => {
  if (eventItem.kind === 'task') {
    router.push(`/tasks/${eventItem.id}`)
  }
}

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
  dayDialogVisible.value = false
  load()
}

const batchGenerate = async () => {
  await ElMessageBox.confirm(`确认为选中的 ${selectedPlanIds.value.length} 条计划生成任务？`, '批量生成')
  const { taskIds } = await http.post('/service-plans/batch-generate-tasks', { ids: selectedPlanIds.value })
  ElMessage.success(`已生成 ${taskIds.length} 个任务`)
  selectedPlanIds.value = []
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

const createVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const customerInstruments = ref([])
const coverage = ref(null)
const emptyForm = (dateKey) => ({
  customerId: null,
  instrumentId: null,
  expectedArriveAt: defaultDateTime(dateKey),
  faultDesc: '',
  priority: 'NORMAL',
  isFree: 0,
  contractId: null,
  remark: '',
})
const form = ref(emptyForm())
const rules = {
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  instrumentId: [{ required: true, message: '请选择仪器', trigger: 'change' }],
  faultDesc: [{ required: true, message: '请描述故障现象', trigger: 'blur' }],
}

function openCreate(dateKey) {
  form.value = emptyForm(dateKey)
  customerInstruments.value = []
  coverage.value = null
  createVisible.value = true
}

async function onCustomerChange(cid) {
  form.value.instrumentId = null
  coverage.value = null
  customerInstruments.value = []
  if (!cid) return
  try { customerInstruments.value = await http.get(`/customers/${cid}/instruments`) } catch (_) {}
}

async function onInstrumentChange(iid) {
  coverage.value = null
  form.value.contractId = null
  form.value.isFree = 0
  if (!iid) return
  try {
    const cov = await http.get('/coverage/check', { params: { instrumentId: iid } })
    coverage.value = cov
    if (cov.covered) {
      form.value.contractId = cov.contractId
      form.value.isFree = 1
    }
  } catch (_) { coverage.value = null }
}

async function submit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    const payload = {
      taskType: 'REPAIR',
      source: 'STAFF',
      customerId: form.value.customerId,
      instrumentId: form.value.instrumentId,
      faultDesc: form.value.faultDesc,
      priority: form.value.priority,
      isFree: form.value.isFree,
      contractId: form.value.contractId,
      expectedArriveAt: form.value.expectedArriveAt || null,
      remark: form.value.remark,
    }
    const id = await http.post('/tasks', payload)
    ElMessage.success(`已创建报修 #${id}`)
    createVisible.value = false
    await load()
    router.push(`/tasks/${id}`)
  } finally { submitting.value = false }
}

const load = async () => {
  loading.value = true
  try {
    const from = `${year.value}-${String(month.value).padStart(2, '0')}-01`
    const lastDay = new Date(year.value, month.value, 0).getDate()
    const to = `${year.value}-${String(month.value).padStart(2, '0')}-${lastDay}`
    const baseParams = { from, to, page: 1, size: 500 }
    if (filterEngineer.value) baseParams.engineerId = filterEngineer.value
    const [planResult, taskResult] = await Promise.all([
      http.get('/service-plans', { params: baseParams }),
      http.get('/tasks', { params: baseParams }),
    ])
    plans.value = planResult.list || planResult
    tasks.value = taskResult.list || []
  } finally { loading.value = false }
}

const loadEngineers = async () => {
  try { engineers.value = await http.get('/engineers') } catch { engineers.value = [] }
}

const loadCustomers = async () => {
  try {
    const d = await http.get('/customers', { params: { page: 1, size: 200 } })
    customers.value = d.list || []
  } catch { customers.value = [] }
}

async function openCreateFromQuery() {
  const dateKey = typeof route.query.date === 'string' ? route.query.date : undefined
  openCreate(dateKey)
  if (route.query.customerId) {
    form.value.customerId = Number(route.query.customerId)
    await onCustomerChange(form.value.customerId)
  }
  if (route.query.instrumentId) {
    form.value.instrumentId = Number(route.query.instrumentId)
    await onInstrumentChange(form.value.instrumentId)
  }
  router.replace({ path: '/calendar' })
}

onMounted(async () => {
  await Promise.all([load(), loadEngineers(), loadCustomers()])
  if (route.query.create === '1') await openCreateFromQuery()
})
</script>

<style scoped>
.kpi-row { margin-bottom: 16px; }
.month-title { margin: 0 14px; font-weight: 600; font-size: 16px; color: var(--rms-c-text); }
.batch-bar { display: flex; align-items: center; gap: 12px; padding: 10px 16px; margin-bottom: 12px; background: var(--rms-c-bg-blue); border-radius: 4px; font-size: 13px; }
.pop-info { margin-bottom: 6px; font-size: 13px; }
.pop-info strong { display: inline-block; width: 70px; }
.plan-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.cal-head { display: grid; grid-template-columns: repeat(7, 1fr); gap: 4px; font-size: 12px; color: var(--rms-c-text-weak); text-align: center; margin-bottom: 4px; }
.cal-grid { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 4px; }
.cal-cell { position: relative; background: var(--rms-c-bg-card); border: 1px solid var(--rms-c-border); border-radius: 3px; min-height: 128px; padding: 6px; font-size: 12px; transition: border-color 0.2s; overflow: visible; }
.cal-cell.has-events { cursor: zoom-in; }
.cal-cell:hover { border-color: var(--rms-c-primary); }
.cal-cell.other { background: var(--rms-c-bg); color: var(--rms-c-text-placeholder); }
.cal-cell.today { background: var(--rms-c-active-bg); border-color: var(--rms-c-primary); }
.date-row { display: flex; align-items: center; justify-content: space-between; height: 20px; margin-bottom: 4px; }
.cal-cell .date { font-weight: 600; font-size: 13px; }
.day-add { width: 20px; height: 20px; border: 0; border-radius: 4px; background: transparent; color: var(--rms-c-text-weak); cursor: pointer; line-height: 18px; font-size: 15px; }
.day-add:hover { background: var(--rms-c-active-bg); color: var(--rms-c-primary); }
.cal-cell .plan-badge { position: absolute; top: 4px; right: 30px; display: inline-flex; align-items: center; justify-content: center; background: var(--rms-c-primary); color: #fff; border-radius: 11px; min-width: 22px; height: 22px; padding: 2px 7px 3px; line-height: 18px; text-align: center; font-size: 12px; font-weight: 600; box-sizing: border-box; overflow: visible; }
.cal-cell .ev { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); padding: 4px 6px; border-radius: 3px; margin-bottom: 3px; font-size: 11px; cursor: pointer; border-left: 3px solid var(--event-border); background: var(--rms-c-bg-blue); background: color-mix(in srgb, var(--event-border) 12%, var(--rms-c-bg-card)); color: var(--event-fg); overflow: hidden; box-shadow: 0 0 0 1px color-mix(in srgb, var(--event-border) 18%, transparent) inset; }
.cal-cell .ev.plan { --event-border: var(--rms-c-info); --event-fg: var(--rms-c-info); }
.cal-cell .ev.plan.pm { --event-border: var(--rms-c-success); --event-fg: var(--rms-c-success); }
.cal-cell .ev.task { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); }
.cal-cell .ev.task-repair { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); }
.cal-cell .ev.task-pm { --event-border: var(--rms-c-success); --event-fg: var(--rms-c-success); }
.cal-cell .ev.task-inspection { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); }
.cal-cell .ev.task-relocation { --event-border: var(--rms-c-warning); --event-fg: var(--rms-c-warning); }
.cal-cell .ev.plan-status-pending, .day-event.plan-status-pending { --event-border: var(--rms-c-warning); --event-fg: var(--rms-c-warning); }
.cal-cell .ev.plan-status-scheduled, .day-event.plan-status-scheduled { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); }
.cal-cell .ev.plan-status-done, .day-event.plan-status-done,
.cal-cell .ev.task-status-done, .day-event.task-status-done,
.cal-cell .ev.task-status-verified, .day-event.task-status-verified { --event-border: var(--rms-c-success); --event-fg: var(--rms-c-success); }
.cal-cell .ev.plan-status-skipped, .day-event.plan-status-skipped,
.cal-cell .ev.task-status-closed, .day-event.task-status-closed { --event-border: var(--rms-c-info); --event-fg: var(--rms-c-info); }
.cal-cell .ev.plan-status-cancelled, .day-event.plan-status-cancelled,
.cal-cell .ev.task-status-cancelled, .day-event.task-status-cancelled { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); }
.cal-cell .ev.task-status-new, .day-event.task-status-new { --event-border: var(--rms-c-info); --event-fg: var(--rms-c-info); }
.cal-cell .ev.task-status-dispatched, .day-event.task-status-dispatched { --event-border: var(--rms-c-warning); --event-fg: var(--rms-c-warning); }
.cal-cell .ev.task-status-en-route, .day-event.task-status-en-route { --event-border: #e67e22; --event-fg: #d46b08; }
.cal-cell .ev.task-status-onsite, .day-event.task-status-onsite { --event-border: #d4a017; --event-fg: #b7791f; }
.cal-cell .ev.task-status-diagnosed, .day-event.task-status-diagnosed { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); }
.cal-cell .ev.task-status-quoting, .day-event.task-status-quoting { --event-border: #8b5cf6; --event-fg: #7c3aed; }
.cal-cell .ev.task-status-repairing, .day-event.task-status-repairing { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); }
.cal-cell .ev.overdue { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); background: var(--rms-c-bg-red); }
.cal-cell .ev .title { font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cal-cell .ev .sub { opacity: 0.82; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cal-cell .more { font-size: 11px; color: var(--rms-c-primary); text-align: center; margin-top: 2px; cursor: zoom-in; font-weight: 600; }
.day-event-list { display: flex; flex-direction: column; gap: 8px; max-height: 62vh; overflow-y: auto; padding-right: 2px; }
.day-event { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 12px; border: 1px solid color-mix(in srgb, var(--event-border) 28%, var(--rms-c-border)); border-left: 4px solid var(--event-border); border-radius: 6px; background: var(--rms-c-bg-blue); background: color-mix(in srgb, var(--event-border) 9%, var(--rms-c-bg-card)); cursor: pointer; }
.day-event.plan { --event-border: var(--rms-c-info); --event-fg: var(--rms-c-info); }
.day-event.task-repair { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); }
.day-event.task-pm, .day-event.plan.pm { --event-border: var(--rms-c-success); --event-fg: var(--rms-c-success); }
.day-event.task-inspection { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); }
.day-event.task-relocation { --event-border: var(--rms-c-warning); --event-fg: var(--rms-c-warning); }
.day-event.plan-status-pending { --event-border: var(--rms-c-warning); --event-fg: var(--rms-c-warning); }
.day-event.plan-status-scheduled { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); }
.day-event.plan-status-done, .day-event.task-status-done, .day-event.task-status-verified { --event-border: var(--rms-c-success); --event-fg: var(--rms-c-success); }
.day-event.plan-status-skipped, .day-event.task-status-closed { --event-border: var(--rms-c-info); --event-fg: var(--rms-c-info); }
.day-event.plan-status-cancelled, .day-event.task-status-cancelled { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); }
.day-event.task-status-new { --event-border: var(--rms-c-info); --event-fg: var(--rms-c-info); }
.day-event.task-status-dispatched { --event-border: var(--rms-c-warning); --event-fg: var(--rms-c-warning); }
.day-event.task-status-en-route { --event-border: #e67e22; --event-fg: #d46b08; }
.day-event.task-status-onsite { --event-border: #d4a017; --event-fg: #b7791f; }
.day-event.task-status-diagnosed { --event-border: var(--rms-c-primary); --event-fg: var(--rms-c-primary); }
.day-event.task-status-quoting { --event-border: #8b5cf6; --event-fg: #7c3aed; }
.day-event.task-status-repairing { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); }
.day-event.overdue { --event-border: var(--rms-c-danger); --event-fg: var(--rms-c-danger); background: var(--rms-c-bg-red); }
.day-event-main { min-width: 0; flex: 1; }
.day-event-title { display: flex; align-items: center; gap: 6px; font-weight: 600; color: var(--rms-c-text); line-height: 1.45; }
.day-event-title .event-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--event-fg); }
.day-event-sub { display: flex; align-items: center; gap: 10px; margin-top: 6px; color: var(--rms-c-text-weak); font-size: 12px; min-width: 0; }
.day-event-sub span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.day-event-actions { flex-shrink: 0; min-width: 64px; text-align: right; }
.coverage-hint { font-size: 12px; margin-top: 6px; padding: 6px 10px; border-radius: 4px; }
.form-hint { font-size: 12px; color: var(--rms-c-text-weak); margin-top: 4px; }
.form-hint.warning { color: var(--rms-c-warning); }
.task-no { font-size: 12px; color: var(--rms-c-text-weak); }
</style>
