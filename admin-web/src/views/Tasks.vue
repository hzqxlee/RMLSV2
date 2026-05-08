<template>
  <div v-loading="loading">
    <h2>服务任务 <el-tag type="info" size="small">维修 · 巡检 · PM · 搬迁统一看板</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">全部任务</div><div class="kpi-value">{{ totalCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">进行中</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ activeCount }}</div><div class="kpi-sub">待派/派工/到场/诊断/维修中</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">SLA 告警</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ slaAlertCount }}</div><div class="kpi-sub">即将/已超时</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">本月已完成</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ doneCount }}</div></el-card></el-col>
    </el-row>

    <div class="page-toolbar">
      <el-button @click="load" size="small">刷新</el-button>
      <div class="spacer"></div>
      <el-button type="primary" size="small" @click="openCreate"><el-icon><Plus /></el-icon>新建报修</el-button>
    </div>

    <div class="kanban">
      <div class="kan-col" v-for="col in cols" :key="col.key">
        <div class="kan-head">
          <span>{{ col.label }}</span>
          <el-tag size="small" :type="col.tone">{{ (kanban[col.key] || []).length }}</el-tag>
        </div>
        <div class="kan-body">
          <div v-for="t in (kanban[col.key] || [])" :key="t.id" :class="['task-card', typeClass(t.taskType)]" @click="$router.push(`/tasks/${t.id}`)">
            <div class="tno">{{ t.taskNo }}</div>
            <div class="tags">
              <el-tag size="small" :type="typeTag(t.taskType)">{{ typeLabel(t.taskType) }}</el-tag>
              <el-tag v-if="t.priority==='URGENT'" size="small" type="danger">紧急</el-tag>
              <el-tag v-if="t.priority==='CRITICAL'" size="small" type="danger" effect="dark">重大</el-tag>
              <el-tag v-if="t.isFree===1" size="small" type="success">合同内</el-tag>
              <el-tag v-if="t.source==='QR'" size="small">扫码</el-tag>
            </div>
            <div class="cust">{{ t.customerName || '—' }} · {{ t.instrumentLabel || '' }}</div>
            <div class="desc">{{ t.faultDesc }}</div>
            <div class="footer">
              <span>{{ t.primaryEngineerName || '未派' }}</span>
              <span v-if="t.slaArriveDeadline" class="sla">SLA {{ fmtDeadline(t.slaArriveDeadline) }}</span>
            </div>
          </div>
          <el-empty v-if="!(kanban[col.key] || []).length" description="无" :image-size="40" />
        </div>
      </div>
    </div>

    <el-dialog v-model="createVisible" title="新建报修" width="640px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="90px">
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
          <div v-if="form.customerId && !customerInstruments.length" style="font-size:12px; color:var(--rms-c-warning); margin-top:4px">
            该客户名下无建档仪器，请先到「仪器管理」新增
          </div>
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
          <div v-if="!coverage?.covered && form.instrumentId" style="font-size:12px; color:var(--rms-c-text-weak); margin-top:4px">
            未覆盖的仪器默认客户自费；如需转为合同内，请先到「合同管理」新建维修合同
          </div>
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
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import http from '../api/http'
import { taskTypeLabel } from '../constants/status'

const router = useRouter()
const route = useRoute()
const loading = ref(false); const kanban = ref({}); const customers = ref([])

const cols = [
  { key: 'NEW', label: '待派工', tone: 'warning' },
  { key: 'DISPATCHED', label: '已派工', tone: '' },
  { key: 'EN_ROUTE', label: '在途中', tone: 'warning' },
  { key: 'ONSITE', label: '到场', tone: '' },
  { key: 'DIAGNOSED', label: '已诊断', tone: '' },
  { key: 'QUOTING', label: '报价中', tone: 'warning' },
  { key: 'REPAIRING', label: '维修中', tone: 'primary' },
  { key: 'DONE', label: '完工', tone: 'success' },
  { key: 'VERIFIED', label: '已验收', tone: 'success' },
  { key: 'CLOSED', label: '已关闭', tone: 'info' },
  { key: 'CANCELLED', label: '已取消', tone: 'danger' },
]
const totalCount = computed(() => Object.values(kanban.value).reduce((s, l) => s + l.length, 0))
const activeCount = computed(() => ['NEW','DISPATCHED','EN_ROUTE','ONSITE','DIAGNOSED','QUOTING','REPAIRING'].reduce((s, k) => s + (kanban.value[k] || []).length, 0))
const doneCount = computed(() => ['DONE','VERIFIED','CLOSED'].reduce((s, k) => s + (kanban.value[k] || []).length, 0))
const slaAlertCount = computed(() => {
  const now = new Date()
  return Object.values(kanban.value).flat().filter(t => t.slaArriveDeadline && new Date(t.slaArriveDeadline) - now < 3600000 * 2).length
})
const typeLabel = taskTypeLabel
const typeTag = t => ({ REPAIR: 'danger', INSPECTION: 'info', PM: 'success', RELOCATION: 'warning' }[t] || '')
const typeClass = t => `type-${(t || '').toLowerCase()}`
const fmtDeadline = iso => {
  const d = new Date(iso); const now = new Date()
  const diff = Math.round((d - now) / 3600000)
  if (diff < 0) return '已超时'
  if (diff < 24) return diff + 'h'
  return Math.round(diff / 24) + 'd'
}
const load = async () => {
  loading.value = true
  try { kanban.value = await http.get('/tasks/kanban') } finally { loading.value = false }
}
const loadCustomers = async () => { const d = await http.get('/customers', { params: { page: 1, size: 100 } }); customers.value = d.list }

// ── 新建报修 ─────────────────────────────────────────────
const createVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const customerInstruments = ref([])
const coverage = ref(null)
const emptyForm = () => ({
  customerId: null, instrumentId: null,
  faultDesc: '', priority: 'NORMAL', isFree: 0,
  contractId: null, remark: '',
})
const form = ref(emptyForm())
const rules = {
  customerId:   [{ required: true, message: '请选择客户', trigger: 'change' }],
  instrumentId: [{ required: true, message: '请选择仪器', trigger: 'change' }],
  faultDesc:    [{ required: true, message: '请描述故障现象', trigger: 'blur' }],
}

function openCreate() {
  form.value = emptyForm()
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
      remark: form.value.remark,
    }
    const id = await http.post('/tasks', payload)
    ElMessage.success(`已创建报修 #${id}`)
    createVisible.value = false
    await load()
    router.push(`/tasks/${id}`)
  } finally { submitting.value = false }
}

onMounted(async () => {
  await Promise.all([load(), loadCustomers()])
  if (route.query.create === '1') {
    form.value = emptyForm()
    if (route.query.customerId) {
      form.value.customerId = Number(route.query.customerId)
      await onCustomerChange(form.value.customerId)
    }
    if (route.query.instrumentId) {
      form.value.instrumentId = Number(route.query.instrumentId)
      onInstrumentChange(form.value.instrumentId)
    }
    createVisible.value = true
    router.replace({ path: '/tasks' })
  }
})
</script>
<style>
.kanban { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
@media (min-width: 1200px) { .kanban { grid-template-columns: repeat(5, 1fr); } }
@media (min-width: 1600px) { .kanban { grid-template-columns: repeat(8, 1fr); } }
@media (min-width: 2000px) { .kanban { grid-template-columns: repeat(11, 1fr); } }
.kan-col { background: var(--rms-c-bg-card); border-radius: 6px; padding: 10px; box-shadow: 0 1px 3px rgba(0,0,0,0.04); min-height: 350px; display: flex; flex-direction: column; }
.kan-head { font-weight: 600; display: flex; justify-content: space-between; align-items: center; padding-bottom: 10px; border-bottom: 1px solid var(--rms-c-border); margin-bottom: 10px; color: var(--rms-c-text); font-size: 13px; }
.kan-body { flex: 1; overflow-y: auto; }
.task-card { background: var(--rms-c-bg); border-left: 3px solid var(--rms-c-text-weak); border-radius: 4px; padding: 8px 10px; margin-bottom: 8px; cursor: pointer; font-size: 12px; transition: all .15s; }
.task-card:hover { background: var(--rms-c-bg-card); box-shadow: 0 4px 10px rgba(0,0,0,0.08); transform: translateY(-1px); }
.task-card.type-repair { border-left-color: var(--rms-c-danger); }
.task-card.type-inspection { border-left-color: var(--rms-c-primary); }
.task-card.type-pm { border-left-color: var(--rms-c-success); }
.task-card.type-relocation { border-left-color: var(--rms-c-warning); }
.task-card .tno { color: var(--rms-c-text-weak); font-size: 11px; }
.task-card .tags { margin: 4px 0; }
.task-card .tags .el-tag { margin-right: 3px; }
.task-card .cust { font-weight: 500; color: var(--rms-c-text); margin: 3px 0; }
.task-card .desc { color: var(--rms-c-text-sub); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; margin-bottom: 4px; }
.task-card .footer { display: flex; justify-content: space-between; color: var(--rms-c-text-weak); font-size: 11px; }
.task-card .sla { color: var(--rms-c-danger); font-weight: 500; }
.coverage-hint { font-size: 12px; margin-top: 6px; padding: 6px 10px; border-radius: 4px; }
</style>
