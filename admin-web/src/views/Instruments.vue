<template>
  <div v-loading="loading">
    <h2>仪器管理 <el-tag type="info" size="small">全局仪器数据库</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">仪器总数</div><div class="kpi-value">{{ total }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">健康</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ healthyCount }}</div><div class="kpi-sub">健康度 ≥ 80</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">亚健康</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ warnCount }}</div><div class="kpi-sub">健康度 60-79</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">未贴二维码</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ noQrCount }}</div><div class="kpi-sub">去维保客户详情批量贴</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar instruments-toolbar">
        <div class="instrument-filters">
          <el-input v-model="keyword" placeholder="序列号/型号" size="small" style="width:200px" @keyup.enter="load" clearable />
          <el-input v-model="brand" placeholder="品牌" size="small" style="width:150px" clearable />
          <el-select v-model="customerFilter" placeholder="所属客户" size="small" filterable clearable style="width:200px" @change="load">
            <el-option v-for="c in customers" :key="c.id" :value="c.id" :label="c.shortName || c.name" />
          </el-select>
          <el-button type="primary" size="small" @click="load">搜索</el-button>
        </div>
        <el-button v-if="auth.canManage" size="small" type="primary" @click="openCreate"><el-icon><Plus /></el-icon>新增仪器</el-button>
      </div>
      <el-table :data="list" size="small" @row-click="goto" class="el-table--clickable instrument-table">
        <el-table-column prop="qrCode" label="二维码" width="88" />
        <el-table-column label="所属客户" min-width="110">
          <template #default="{row}">
            <div style="font-weight:500">{{ row.customerShortName || row.customerName || '—' }}</div>
            <div v-if="row.siteName" style="font-size:12px; color:var(--rms-c-text-weak)">{{ row.siteName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="品牌/型号" min-width="120">
          <template #default="{row}">
            <div style="font-weight:500">{{ row.brand }} {{ row.model }}</div>
            <div style="font-size:12px; color:var(--rms-c-text-weak)">{{ row.category }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="serialNo" label="序列号" width="86" />
        <el-table-column label="健康度" width="60" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="row.healthScore >= 80 ? 'success' : (row.healthScore >= 60 ? 'warning' : 'danger')">{{ row.healthScore }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="累计维修" width="62" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="(row.totalRepairs || 0) >= 3 ? 'danger' : ''">{{ row.totalRepairs || 0 }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="二维码" width="54" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="row.qrPrinted === 1 ? 'success' : 'warning'">{{ row.qrPrinted === 1 ? '已贴' : '未贴' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="112"
          align="right"
          header-align="right"
          class-name="instrument-actions-column"
          header-class-name="instrument-actions-header"
        >
          <template #default="{row}">
            <div class="instrument-actions">
              <el-button size="small" link type="primary" @click.stop="goto(row)">详情</el-button>
              <el-button v-if="auth.canManage" size="small" link type="warning" @click.stop="openRepair(row)">报修</el-button>
              <el-button v-if="auth.canManage" size="small" link type="danger" @click.stop="removeInstrument(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div style="display:flex; justify-content:flex-end; margin-top:12px">
        <el-pagination background layout="total, prev, pager, next" :total="total" :page-size="pageSize" v-model:current-page="page" @current-change="load" />
      </div>
    </el-card>

    <el-dialog v-model="createVisible" title="新增仪器" width="640px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="90px">
        <el-row :gutter="12">
          <el-col :span="24">
            <el-form-item label="所属客户" prop="customerId">
              <el-select v-model="form.customerId" filterable placeholder="必选，仪器必须挂在某个客户下" style="width:100%" @change="onCustomerChange">
                <el-option v-for="c in customers" :key="c.id" :value="c.id" :label="c.name" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="站点">
              <el-select v-model="form.siteId" placeholder="可选，选客户后自动加载站点" :disabled="!form.customerId" clearable style="width:100%">
                <el-option v-for="s in sites" :key="s.id" :value="s.id" :label="s.name + (s.address ? ' · ' + s.address : '')" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="品牌" prop="brand">
              <el-input v-model="form.brand" placeholder="如 Agilent / Shimadzu" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="型号" prop="model">
              <el-input v-model="form.model" placeholder="如 HP6890" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="序列号">
              <el-input v-model="form.serialNo" placeholder="SN" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="类别">
              <el-input v-model="form.category" placeholder="如 色谱-气相" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="资产编号">
              <el-input v-model="form.assetNo" placeholder="客户内部资产编号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="备注">
              <el-input v-model="form.remark" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()
const goto = (row) => router.push(`/instruments/${row.id}`)
const list = ref([]); const total = ref(0); const keyword = ref(''); const brand = ref(''); const loading = ref(false)
const page = ref(1); const pageSize = 20
const customerFilter = ref(null)
const customers = ref([])
const healthyCount = computed(() => list.value.filter(x => x.healthScore >= 80).length)
const warnCount = computed(() => list.value.filter(x => x.healthScore >= 60 && x.healthScore < 80).length)
const noQrCount = computed(() => list.value.filter(x => x.qrPrinted !== 1).length)

const load = async () => {
  loading.value = true
  try {
    const params = { page: page.value, size: pageSize, keyword: keyword.value, brand: brand.value }
    if (customerFilter.value) params.customerId = customerFilter.value
    const d = await http.get('/instruments', { params })
    list.value = d.list; total.value = d.total
  } finally { loading.value = false }
}

async function loadCustomers() {
  try {
    const d = await http.get('/customers', { params: { page: 1, size: 200 } })
    customers.value = d.list
  } catch (_) { customers.value = [] }
}

function instrumentName(row) {
  return `${row.brand || ''} ${row.model || ''}`.trim() || row.serialNo || row.qrCode || '该仪器'
}

async function removeInstrument(row) {
  try {
    await ElMessageBox.confirm(
      `确定要删除 ${instrumentName(row)} 吗？删除后该仪器将从清单中隐藏，历史任务记录会保留。`,
      '删除仪器',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      }
    )
  } catch (_) { return }
  await http.delete(`/instruments/${row.id}`)
  ElMessage.success('仪器已删除')
  await load()
}

onMounted(async () => { await Promise.all([load(), loadCustomers()]) })

// ── 新增仪器 ──────────────────────────────────────────────
const createVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const sites = ref([])
const emptyForm = () => ({
  customerId: null, siteId: null,
  brand: '', model: '', serialNo: '', category: '',
  assetNo: '', remark: '',
})
const form = ref(emptyForm())
const rules = {
  customerId: [{ required: true, message: '请选择所属客户', trigger: 'change' }],
  brand:      [{ required: true, message: '请输入品牌', trigger: 'blur' }],
  model:      [{ required: true, message: '请输入型号', trigger: 'blur' }],
}

function openCreate() {
  form.value = emptyForm()
  sites.value = []
  createVisible.value = true
}

async function onCustomerChange(customerId) {
  form.value.siteId = null
  sites.value = []
  if (!customerId) return
  try {
    sites.value = await http.get(`/customers/${customerId}/sites`)
  } catch (_) { sites.value = [] }
}

async function submit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    const id = await http.post('/instruments', form.value)
    ElMessage.success('仪器已创建')
    createVisible.value = false
    await load()
    router.push(`/instruments/${id}`)
  } finally { submitting.value = false }
}

function openRepair(row) {
  router.push({ path: '/calendar', query: { create: 1, customerId: row.customerId, instrumentId: row.id } })
}
</script>
<style scoped>
.instruments-toolbar {
  justify-content: space-between;
}

.instrument-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.instruments-toolbar > .el-button {
  margin-left: auto;
}

.instrument-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  width: 100%;
}

.instrument-actions :deep(.el-button) {
  margin-left: 0;
}

.instrument-actions :deep(.el-button.is-link) {
  padding-left: 0;
  padding-right: 0;
}

.instrument-table :deep(.el-table__cell.is-center .cell) {
  padding-left: 4px !important;
  padding-right: 4px !important;
}

:deep(.instrument-actions-column .cell),
:deep(.instrument-actions-header .cell) {
  display: flex;
  justify-content: flex-end;
  padding-right: 0 !important;
  padding-left: 4px !important;
}
</style>
