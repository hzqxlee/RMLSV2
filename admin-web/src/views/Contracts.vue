<template>
  <div v-loading="loading">
    <h2>合同管理 <el-tag type="info" size="small">全量视图</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">合同总数</div><div class="kpi-value">{{ total }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">履约中</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ activeCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">待审批</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ pendingCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">合同总金额</div><div class="kpi-value">¥ {{ totalAmountLabel }}</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <el-select v-model="typeFilter" placeholder="合同类型" clearable size="small" style="width:140px" @change="load">
          <el-option value="AMC" label="包年维保" />
          <el-option value="REPAIR" label="维修" />
          <el-option value="RELOCATION" label="搬迁" />
        </el-select>
        <el-select v-model="statusFilter" placeholder="状态" clearable size="small" style="width:140px" @change="load">
          <el-option value="DRAFT" label="草稿" />
          <el-option value="PENDING_APPROVAL" label="待审批" />
          <el-option value="ACTIVE" label="履约中" />
          <el-option value="EXPIRED" label="已到期" />
          <el-option value="TERMINATED" label="已终止" />
        </el-select>
        <div class="spacer"></div>
        <el-button v-if="auth.canManage" size="small" type="primary" @click="openCreate"><el-icon><Plus /></el-icon>新建合同</el-button>
      </div>
      <el-table :data="list" size="small" @row-click="goto" class="el-table--clickable">
        <el-table-column prop="contractNo" label="合同号" width="150" />
        <el-table-column label="客户" min-width="160">
          <template #default="{row}">{{ customerName(row.customerId) }}</template>
        </el-table-column>
        <el-table-column label="类型" width="100">
          <template #default="{row}">
            <el-tag size="small" :type="row.contractType === 'AMC' ? 'success' : (row.contractType === 'REPAIR' ? 'warning' : 'info')">
              {{ typeLabel(row.contractType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="起止" width="240">
          <template #default="{row}">{{ row.startDate }} ~ {{ row.endDate }}</template>
        </el-table-column>
        <el-table-column label="金额" width="140" align="right">
          <template #default="{row}">¥ {{ Number(row.amount).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column label="报告周期" width="100">
          <template #default="{row}">{{ cycleLabel(row.reportCycle) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{row}"><el-tag size="small" :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template #default="{row}"><el-button size="small" link type="primary" @click.stop="goto(row)">详情</el-button></template>
        </el-table-column>
      </el-table>
      <div style="display:flex; justify-content:flex-end; margin-top:12px">
        <el-pagination background layout="total, prev, pager, next" :total="total" :page-size="pageSize" v-model:current-page="page" @current-change="load" />
      </div>
    </el-card>

    <el-dialog v-model="createVisible" title="新建合同" width="640px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="100px">
        <el-row :gutter="12">
          <el-col :span="24">
            <el-form-item label="客户" prop="customerId">
              <el-select v-model="form.customerId" filterable placeholder="必选" style="width:100%">
                <el-option v-for="c in customers" :key="c.id" :value="c.id" :label="c.name" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="合同类型" prop="contractType">
              <el-select v-model="form.contractType" style="width:100%" @change="onContractTypeChange">
                <el-option value="AMC" label="包年维保（AMC）" />
                <el-option value="REPAIR" label="按次维修" />
                <el-option value="RELOCATION" label="搬迁项目" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="合同金额" prop="amount">
              <el-input-number v-model="form.amount" :min="0" :precision="2" :step="1000" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="合同模板">
              <el-select v-model="form.templateId" clearable placeholder="选一个内置模板，会自动填入服务范围和付款条款" :disabled="!form.contractType" style="width:100%" @change="onTemplateChange">
                <el-option v-for="t in filteredTemplates" :key="t.id" :value="t.id" :label="t.name">
                  <div style="line-height:1.3">
                    <div style="font-weight:500">{{ t.name }}</div>
                    <div style="font-size:12px; color:var(--rms-c-text-weak)">{{ t.description }}</div>
                  </div>
                </el-option>
              </el-select>
            </el-form-item>
          </el-col>
          <template v-if="form.contractType === 'AMC'">
            <el-col :span="12">
              <el-form-item label="开始日期" prop="startDate">
                <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="结束日期" prop="endDate">
                <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="报告周期">
                <el-select v-model="form.reportCycle" style="width:100%">
                  <el-option value="MONTHLY" label="月报" />
                  <el-option value="QUARTERLY" label="季报" />
                  <el-option value="SEMI_ANNUAL" label="半年报" />
                  <el-option value="ANNUAL" label="年报" />
                  <el-option value="NONE" label="无" />
                </el-select>
              </el-form-item>
            </el-col>
          </template>
          <el-col :span="12" v-if="form.contractType === 'REPAIR'">
            <el-form-item label="维修质保期" prop="warrantyMonths">
              <el-select v-model="form.warrantyMonths" placeholder="请选择" style="width:100%">
                <el-option v-for="m in WARRANTY_MONTHS_OPTIONS" :key="m" :value="m" :label="m + ' 个月'" />
              </el-select>
              <div style="font-size:12px; color:var(--rms-c-text-weak); margin-top:4px">
                本合同维修完工后的免费保修期限，此期内同仪器再次故障可走 AI 报修免费处理
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="签订日期">
              <el-date-picker v-model="form.signedDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="付款条款">
              <el-input v-model="form.paymentTerms" placeholder="如：合同签订后 30 天内付款 50%，验收后付 40%，质保期满付 10%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button :loading="drafting" @click="downloadDraft"><el-icon><Document /></el-icon>下载初稿 Word</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存为草稿</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus, Document } from '@element-plus/icons-vue'
import { contractTypeLabel, contractStatusLabel, contractStatusType } from '../constants/status'
import http, { httpPostBlob } from '../api/http'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()
const goto = (row) => router.push(`/contracts/${row.id}`)
const list = ref([]); const total = ref(0); const typeFilter = ref(''); const statusFilter = ref(''); const loading = ref(false)
const page = ref(1); const pageSize = 20
const customers = ref([])
const customerById = computed(() => Object.fromEntries(customers.value.map(c => [c.id, c])))
const customerName = id => (customerById.value[id]?.shortName) || (customerById.value[id]?.name) || '—'

const activeCount = computed(() => list.value.filter(x => x.status === 'ACTIVE').length)
const pendingCount = computed(() => list.value.filter(x => x.status === 'PENDING_APPROVAL' || x.status === 'DRAFT').length)
const totalAmountLabel = computed(() => (list.value.reduce((s, x) => s + Number(x.amount || 0), 0) / 10000).toFixed(1) + ' 万')
const typeLabel = contractTypeLabel
const cycleLabel = v => ({ MONTHLY:'月报', QUARTERLY:'季报', SEMI_ANNUAL:'半年报', ANNUAL:'年报', NONE:'无' }[v] || v)
const statusLabel = contractStatusLabel
const statusType = contractStatusType

const load = async () => {
  loading.value = true
  try {
    const d = await http.get('/contracts', { params: { page: page.value, size: pageSize, type: typeFilter.value, status: statusFilter.value } })
    list.value = d.list; total.value = d.total
  } finally { loading.value = false }
}

async function loadCustomers() {
  try {
    const d = await http.get('/customers', { params: { page: 1, size: 200 } })
    customers.value = d.list
  } catch (_) { customers.value = [] }
}

onMounted(async () => { await Promise.all([load(), loadCustomers()]) })

// ── 新建合同 ──────────────────────────────────────────────
const createVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const WARRANTY_MONTHS_OPTIONS = [1, 2, 3, 6, 9, 12, 18, 24, 36]
const emptyForm = () => ({
  customerId: null, contractType: 'AMC', templateId: null,
  startDate: '', endDate: '',
  amount: null, reportCycle: 'QUARTERLY',
  signedDate: '', paymentTerms: '', remark: '',
  warrantyMonths: 6,
})
const form = ref(emptyForm())
const templates = ref([])
const filteredTemplates = computed(() => templates.value.filter(t => t.contractType === form.value.contractType))
const rules = computed(() => ({
  customerId:   [{ required: true, message: '请选择客户', trigger: 'change' }],
  contractType: [{ required: true, message: '请选择合同类型', trigger: 'change' }],
  amount:       [{ required: true, message: '请输入合同金额', trigger: 'blur' }],
  ...(form.value.contractType === 'AMC' ? {
    startDate: [{ required: true, message: '请选开始日期', trigger: 'change' }],
    endDate:   [{ required: true, message: '请选结束日期', trigger: 'change' }],
  } : {}),
  ...(form.value.contractType === 'REPAIR' ? {
    warrantyMonths: [{ required: true, message: '请选择维修质保期', trigger: 'change' }],
  } : {}),
}))

async function loadTemplates() {
  try {
    templates.value = await http.get('/contract-templates')
  } catch (_) { templates.value = [] }
}

function openCreate() {
  form.value = emptyForm()
  createVisible.value = true
  if (!templates.value.length) loadTemplates()
}

function onContractTypeChange() {
  // 换了类型，清掉模板选择和自动填的内容
  form.value.templateId = null
  if (form.value.contractType !== 'AMC') {
    form.value.startDate = ''
    form.value.endDate = ''
  }
}

function onTemplateChange(id) {
  if (!id) return
  const t = templates.value.find(x => x.id === id)
  if (!t) return
  if (t.paymentTermsDefault && !form.value.paymentTerms) form.value.paymentTerms = t.paymentTermsDefault
  if (t.description && !form.value.remark) form.value.remark = '（模板：' + t.name + '）\n' + (t.description || '')
}
async function submit() {
  await formRef.value.validate()
  if (form.value.startDate && form.value.endDate && form.value.endDate <= form.value.startDate) {
    ElMessage.error('结束日期必须晚于开始日期'); return
  }
  submitting.value = true
  try {
    const id = await http.post('/contracts', form.value)
    ElMessage.success('合同已创建（草稿状态）')
    createVisible.value = false
    await load()
    router.push(`/contracts/${id}`)
  } finally { submitting.value = false }
}

// ── 下载合同初稿 Word（绕过 http 拦截器，需要 blob 响应） ──────
const drafting = ref(false)
async function downloadDraft() {
  if (!form.value.customerId || !form.value.contractType) {
    ElMessage.warning('请至少填好客户和合同类型'); return
  }
  drafting.value = true
  try {
    const res = await httpPostBlob('/contracts/draft-docx', form.value)
    const cn = (customerById.value[form.value.customerId]?.shortName) || '合同'
    triggerDownload(res.data, `${cn}-初稿.docx`)
  } catch (e) {
    ElMessage.error('生成失败：' + (e?.message || '未知错误'))
  } finally { drafting.value = false }
}

function triggerDownload(blob, filename) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url; a.download = filename
  document.body.appendChild(a); a.click()
  setTimeout(() => { document.body.removeChild(a); URL.revokeObjectURL(url) }, 0)
}
</script>
