<template>
  <div v-loading="loading">
    <h2>我的待办 <el-tag type="info" size="small">{{ roleLabel }}</el-tag></h2>

    <!-- ============ 工程师：个人任务 ============ -->
    <template v-if="isEngineer">
      <el-row :gutter="16" class="kpi-row">
        <el-col :span="6"><el-card><div class="kpi-label">待处理</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ engKpi.openCount || 0 }}</div><div class="kpi-sub">未完结任务</div></el-card></el-col>
        <el-col :span="6"><el-card><div class="kpi-label">本月完成</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ engKpi.doneMonth || 0 }}</div><div class="kpi-sub">VERIFIED / CLOSED</div></el-card></el-col>
        <el-col :span="6"><el-card><div class="kpi-label">本年完成</div><div class="kpi-value">{{ engKpi.doneYear || 0 }}</div><div class="kpi-sub">{{ currentYear }} 年累计</div></el-card></el-col>
        <el-col :span="6"><el-card><div class="kpi-label">平均处理时长</div><div class="kpi-value">{{ avgLabel }}</div><div class="kpi-sub">创建到完工</div></el-card></el-col>
      </el-row>
      <el-row :gutter="16">
        <el-col :span="14">
          <el-card>
            <template #header><span>我的待办 <el-tag v-if="upcomingTasks.length" size="small" type="warning" style="margin-left:6px">{{ upcomingTasks.length }}</el-tag></span></template>
            <el-empty v-if="upcomingTasks.length === 0" description="暂无待办任务" :image-size="60" />
            <el-table v-else :data="upcomingTasks" size="small" class="el-table--clickable" @row-click="r => $router.push(`/tasks/${r.id}`)">
              <el-table-column prop="taskNo" label="任务号" width="130" />
              <el-table-column label="类型" width="80"><template #default="{row}"><el-tag size="small" :type="typeTag(row.taskType)">{{ typeLabel(row.taskType) }}</el-tag></template></el-table-column>
              <el-table-column label="客户/仪器" min-width="180">
                <template #default="{row}">
                  <div style="font-weight:500">{{ row.customerShortName || row.customerName || '—' }}</div>
                  <div style="font-size:12px; color:var(--rms-c-text-weak)">{{ row.brand }} {{ row.model }}</div>
                </template>
              </el-table-column>
              <el-table-column prop="faultDesc" label="描述" show-overflow-tooltip />
              <el-table-column label="SLA" width="110">
                <template #default="{row}">
                  <span v-if="row.slaArriveDeadline" :class="slaClass(row.slaArriveDeadline)">{{ fmtSla(row.slaArriveDeadline) }}</span>
                  <span v-else style="color:var(--rms-c-text-placeholder)">—</span>
                </template>
              </el-table-column>
            </el-table>
          </el-card>
        </el-col>
        <el-col :span="10">
          <el-card>
            <template #header><span>最近完成 <el-tag v-if="recentDone.length" size="small" type="success" style="margin-left:6px">{{ recentDone.length }}</el-tag></span></template>
            <el-empty v-if="recentDone.length === 0" description="暂无已完成" :image-size="60" />
            <div v-else class="list-box">
              <div v-for="t in recentDone" :key="t.id" class="list-item" @click="$router.push(`/tasks/${t.id}`)">
                <div class="list-line"><span class="list-title">{{ t.taskNo }}</span><el-tag size="small" :type="typeTag(t.taskType)">{{ typeLabel(t.taskType) }}</el-tag><span style="margin-left:auto; font-size:11px; color:var(--rms-c-text-weak)">{{ fmtFinished(t.finishedAt) }}</span></div>
                <div class="list-sub">{{ t.customerShortName || t.customerName || '—' }} · {{ t.brand }} {{ t.model }}</div>
              </div>
            </div>
          </el-card>
        </el-col>
      </el-row>
    </template>

    <!-- ============ 老板：合同/采购/差旅 审批 ============ -->
    <template v-else-if="isBoss">
      <el-row :gutter="16" class="kpi-row">
        <el-col :span="8"><el-card><div class="kpi-label">待审批合同</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ pendingContracts.length }}</div><div class="kpi-sub">草稿 / 待审批</div></el-card></el-col>
        <el-col :span="8"><el-card><div class="kpi-label">待审批采购</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ pendingProc.length }}</div><div class="kpi-sub">老板终审</div></el-card></el-col>
        <el-col :span="8"><el-card><div class="kpi-label">待审批差旅</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ pendingExpenses.length }}</div><div class="kpi-sub">工程师报销</div></el-card></el-col>
      </el-row>
      <el-row :gutter="16">
        <el-col :span="8">
          <el-card>
            <template #header><span>待审批合同 <el-tag v-if="pendingContracts.length" size="small" type="warning" style="margin-left:6px">{{ pendingContracts.length }}</el-tag></span></template>
            <el-empty v-if="pendingContracts.length === 0" description="暂无" :image-size="60" />
            <div v-else class="list-box">
              <div v-for="c in pendingContracts" :key="c.id" class="list-item" @click="$router.push(`/contracts/${c.id}`)">
                <div class="list-line"><span class="list-title">{{ c.contractNo }}</span><el-tag size="small" :type="contractTypeTag(c.contractType)">{{ contractTypeLabel(c.contractType) }}</el-tag><el-tag size="small" :type="contractStatusTag(c.status)" style="margin-left:4px">{{ contractStatusLabel(c.status) }}</el-tag></div>
                <div class="list-sub">{{ c.startDate || '—' }} ~ {{ c.endDate || '—' }}</div>
              </div>
            </div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header><span>待审批采购 <el-tag v-if="pendingProc.length" size="small" type="danger" style="margin-left:6px">{{ pendingProc.length }}</el-tag></span></template>
            <el-empty v-if="pendingProc.length === 0" description="暂无" :image-size="60" />
            <div v-else class="list-box">
              <div v-for="p in pendingProc" :key="p.id" class="list-item" @click="$router.push('/procurement')">
                <div class="list-line"><span class="list-title">{{ p.requestNo }}</span><el-tag size="small" :type="p.priority === 'URGENT' ? 'danger' : 'info'" style="margin-left:4px">{{ p.priority }}</el-tag><span style="margin-left:auto">¥ {{ fmtAmount(p.totalEstimated) }}</span></div>
                <div class="list-sub">{{ p.applicantName }} · {{ p.reason }}</div>
              </div>
            </div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header>
              <span>待审批差旅 <el-tag v-if="pendingExpenses.length" size="small" type="info" style="margin-left:6px">{{ pendingExpenses.length }}</el-tag></span>
            </template>
            <el-empty v-if="pendingExpenses.length === 0" description="暂无" :image-size="60" />
            <div v-else class="list-box">
              <div v-for="e in pendingExpenses" :key="e.id" class="list-item">
                <div class="list-line">
                  <span class="list-title">{{ expenseTypeLabel(e.expenseType) }}</span>
                  <span style="margin-left:auto">¥ {{ fmtAmount(e.amount) }}</span>
                </div>
                <div class="list-sub">
                  <span>{{ e.engineerName }} · 任务 #{{ e.taskId }} · {{ e.occurredOn }}</span>
                </div>
                <div class="list-actions">
                  <el-button size="small" type="success" @click.stop="approveExpense(e)">通过</el-button>
                  <el-button size="small" type="danger" @click.stop="rejectExpense(e)">驳回</el-button>
                </div>
              </div>
            </div>
          </el-card>
        </el-col>
      </el-row>
    </template>

    <!-- ============ 后勤：派工 + 采购执行 ============ -->
    <template v-else-if="isStaff">
      <el-row :gutter="16" class="kpi-row">
        <el-col :span="12"><el-card><div class="kpi-label">待派工</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ unassignedTasks.length }}</div><div class="kpi-sub">NEW 且未指派</div></el-card></el-col>
        <el-col :span="12"><el-card><div class="kpi-label">待执行采购</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ approvedProc.length }}</div><div class="kpi-sub">老板已批，后勤去下单</div></el-card></el-col>
      </el-row>
      <el-row :gutter="16">
        <el-col :span="12">
          <el-card>
            <template #header><span>待派工任务 <el-tag v-if="unassignedTasks.length" size="small" type="danger" style="margin-left:6px">{{ unassignedTasks.length }}</el-tag></span></template>
            <el-empty v-if="unassignedTasks.length === 0" description="暂无" :image-size="60" />
            <div v-else class="list-box">
              <div v-for="t in unassignedTasks" :key="t.id" class="list-item" @click="$router.push(`/tasks/${t.id}`)">
                <div class="list-line"><span class="list-title">{{ t.taskNo }}</span><el-tag size="small" :type="typeTag(t.taskType)">{{ typeLabel(t.taskType) }}</el-tag><el-tag v-if="t.priority === 'URGENT'" size="small" type="danger" style="margin-left:4px">紧急</el-tag><el-tag v-else-if="t.priority === 'CRITICAL'" size="small" type="danger" effect="dark" style="margin-left:4px">重大</el-tag></div>
                <div class="list-sub">{{ t.customerName || '—' }} · {{ t.faultDesc }}</div>
              </div>
            </div>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card>
            <template #header><span>待执行采购 <el-tag v-if="approvedProc.length" size="small" type="primary" style="margin-left:6px">{{ approvedProc.length }}</el-tag></span></template>
            <el-empty v-if="approvedProc.length === 0" description="暂无" :image-size="60" />
            <div v-else class="list-box">
              <div v-for="p in approvedProc" :key="p.id" class="list-item" @click="$router.push('/procurement')">
                <div class="list-line"><span class="list-title">{{ p.requestNo }}</span><span style="margin-left:auto">¥ {{ fmtAmount(p.totalEstimated) }}</span></div>
                <div class="list-sub">{{ p.applicantName }} · 老板已批 · 去下单</div>
              </div>
            </div>
          </el-card>
        </el-col>
      </el-row>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { taskTypeLabel } from '../constants/status'

const auth = useAuthStore()
const currentYear = new Date().getFullYear()

const hasRole = r => (auth.user?.roles || []).includes(r)
const isBoss = computed(() => hasRole('BOSS'))
const isStaff = computed(() => hasRole('STAFF') && !isBoss.value)
const isEngineer = computed(() => hasRole('ENGINEER') && !hasRole('BOSS') && !hasRole('STAFF'))
const roleLabel = computed(() => isEngineer.value ? '工程师视角' : (isBoss.value ? '老板视角' : '后勤视角'))

const loading = ref(false)

// 工程师数据
const engKpi = ref({})
const upcomingTasks = ref([])
const recentDone = ref([])

// 老板数据
const pendingContracts = ref([])
const pendingProc = ref([])
const pendingExpenses = ref([])

// 后勤数据
const kanban = ref({})
const approvedProc = ref([])
const unassignedTasks = computed(() => (kanban.value.NEW || []).filter(t => !t.primaryEngineerId))

const load = async () => {
  loading.value = true
  try {
    if (isEngineer.value) {
      const d = await http.get('/stats/me')
      engKpi.value = d.kpi || {}
      upcomingTasks.value = d.upcomingTasks || []
      recentDone.value = d.recentDone || []
    } else if (isBoss.value) {
      const [pending, draft, procReview, procApprove, exp] = await Promise.all([
        http.get('/contracts', { params: { page: 1, size: 20, status: 'PENDING_APPROVAL' } }).catch(() => ({ list: [] })),
        http.get('/contracts', { params: { page: 1, size: 20, status: 'DRAFT' } }).catch(() => ({ list: [] })),
        http.get('/purchase-requests', { params: { page: 1, size: 20, status: 'PENDING_REVIEW' } }).catch(() => ({ list: [] })),
        http.get('/purchase-requests', { params: { page: 1, size: 20, status: 'PENDING_APPROVAL' } }).catch(() => ({ list: [] })),
        http.get('/cost/expense/pending').catch(() => []),
      ])
      pendingContracts.value = [...(pending.list || []), ...(draft.list || [])]
      // 采购两段合并：待审核 + 待审批，都是老板的活
      pendingProc.value = [...(procReview.list || []), ...(procApprove.list || [])]
      pendingExpenses.value = Array.isArray(exp) ? exp : []
    } else if (isStaff.value) {
      const [kb, approved] = await Promise.all([
        http.get('/tasks/kanban').catch(() => ({})),
        http.get('/purchase-requests', { params: { page: 1, size: 20, status: 'APPROVED' } }).catch(() => ({ list: [] })),
      ])
      kanban.value = kb || {}
      approvedProc.value = approved.list || []
    }
  } finally { loading.value = false }
}
onMounted(load)

const typeLabel = taskTypeLabel
const typeTag = t => ({ REPAIR: 'danger', INSPECTION: 'info', PM: 'success', RELOCATION: 'warning' }[t] || '')
const contractTypeLabel = t => ({ AMC: '年保', REPAIR: '维修', RELOCATION: '搬迁' }[t] || t || '—')
const contractTypeTag = t => ({ AMC: 'success', REPAIR: 'warning', RELOCATION: 'info' }[t] || '')
const contractStatusLabel = s => ({ DRAFT: '草稿', PENDING_APPROVAL: '待审批' }[s] || s || '—')
const contractStatusTag = s => ({ DRAFT: 'info', PENDING_APPROVAL: 'warning' }[s] || '')
const expenseTypeLabel = t => ({ TOLL: '过路费', PARKING: '停车', FUEL: '油费', MEAL: '餐饮', LODGING: '住宿', OTHER: '其他' }[t] || t || '其他')
const fmtAmount = a => a == null ? '0.00' : Number(a).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

const avgLabel = computed(() => {
  const h = engKpi.value.avgHours
  if (h == null) return '—'
  const n = Number(h)
  if (n >= 24) return (n / 24).toFixed(1) + ' 天'
  return Math.round(n) + ' 小时'
})

const fmtSla = iso => {
  if (!iso) return '—'
  const diff = Math.round((new Date(iso) - new Date()) / 3600000)
  if (diff < 0) return '已超时 ' + (-diff) + 'h'
  if (diff < 24) return diff + ' 小时内'
  return Math.round(diff / 24) + ' 天内'
}
const slaClass = iso => {
  const diff = (new Date(iso) - new Date()) / 3600000
  if (diff < 0) return 'sla-overdue'
  if (diff < 4) return 'sla-urgent'
  return 'sla-normal'
}
const fmtFinished = iso => {
  if (!iso) return ''
  const d = new Date(iso)
  const diff = Math.round((new Date() - d) / (3600000 * 24))
  if (diff === 0) return '今天'
  if (diff === 1) return '昨天'
  if (diff < 7) return diff + ' 天前'
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

// ── 差旅审批动作 ──────────────────────────────────────
async function approveExpense(e) {
  try { await http.post(`/cost/expense/${e.id}/approve`) } catch (_) { return }
  ElMessage.success('已通过')
  pendingExpenses.value = pendingExpenses.value.filter(x => x.id !== e.id)
}
async function rejectExpense(e) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt('驳回原因', '确认驳回', { inputPlaceholder: '必填', inputPattern: /.+/, inputErrorMessage: '请填驳回原因' })
    reason = r.value
  } catch (_) { return }
  try { await http.post(`/cost/expense/${e.id}/reject`, { reason }) } catch (_) { return }
  ElMessage.success('已驳回')
  pendingExpenses.value = pendingExpenses.value.filter(x => x.id !== e.id)
}
</script>

<style scoped>
.sla-overdue { color: var(--rms-c-danger); font-weight: 500; }
.sla-urgent { color: var(--rms-c-warning); font-weight: 500; }
.sla-normal { color: var(--rms-c-text-sub); }
.list-box { max-height: 420px; overflow-y: auto; }
.list-item {
  padding: 10px 4px;
  border-bottom: 1px dashed var(--rms-c-border);
  cursor: pointer;
}
.list-item:last-child { border-bottom: 0; }
.list-item:hover { background: var(--rms-c-active-bg); }
.list-line {
  display: flex; align-items: center; gap: 8px;
  font-size: var(--rms-font-base); color: var(--rms-c-text);
}
.list-title { font-weight: var(--rms-fw-medium); }
.list-sub {
  font-size: var(--rms-font-sm); color: var(--rms-c-text-weak); margin-top: 3px;
}
.list-actions {
  margin-top: 6px; display: flex; gap: 6px; justify-content: flex-end;
}
</style>
