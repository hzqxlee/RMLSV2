<template>
  <div v-loading="loading">
    <h2>财务管理 <el-tag type="info" size="small">发票 · 回款 · 应收</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">已开发票</div><div class="kpi-value">¥ {{ fmt10k(totalInvoiced) }}</div><div class="kpi-sub">{{ invoices.length }} 张</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">已回款</div><div class="kpi-value" style="color:var(--rms-c-success)">¥ {{ fmt10k(totalPaid) }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">未回款</div><div class="kpi-value" style="color:var(--rms-c-danger)">¥ {{ fmt10k(totalOutstanding) }}</div><div class="kpi-sub">{{ outstandingCount }} 家客户</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">回款率</div><div class="kpi-value" :style="{color: paidPct >= 80 ? 'var(--rms-c-success)' : 'var(--rms-c-warning)'}">{{ paidPct.toFixed(0) }}%</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <div class="spacer"></div>
        <el-button type="primary" @click="openInvoiceForm()">新建发票</el-button>
        <el-button type="success" @click="openPaymentForm()">录入回款</el-button>
      </div>
      <el-tabs v-model="tab">
        <el-tab-pane label="发票管理" name="invoice">
          <el-table :data="invoices" size="small">
            <el-table-column prop="invoiceNo" label="发票号" width="170" />
            <el-table-column prop="customerName" label="客户" min-width="180" />
            <el-table-column label="类型" width="90">
              <template #default="{row}"><el-tag size="small" :type="row.invoiceType === 'SPECIAL' ? 'warning' : 'info'">{{ row.invoiceType === 'SPECIAL' ? '专票' : '普票' }}</el-tag></template>
            </el-table-column>
            <el-table-column label="金额" width="140" align="right">
              <template #default="{row}"><b>¥ {{ Number(row.totalAmount).toLocaleString() }}</b></template>
            </el-table-column>
            <el-table-column prop="issuedDate" label="开票日期" width="120" />
            <el-table-column label="状态" width="100">
              <template #default="{row}"><el-tag size="small" :type="row.status === 'ISSUED' ? 'success' : (row.status === 'VOID' ? 'danger' : 'info')">{{ statusLabel(row.status) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作" width="120">
              <template #default="{row}">
                <el-button v-if="row.status === 'DRAFT'" size="small" link type="primary" @click="issue(row.id)">开具</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="回款记录" name="payment">
          <el-table :data="payments" size="small">
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column prop="customerName" label="客户" min-width="180" />
            <el-table-column prop="paidDate" label="到账日期" width="120" />
            <el-table-column label="金额" width="150" align="right">
              <template #default="{row}"><b style="color:var(--rms-c-success)">¥ {{ Number(row.amount).toLocaleString() }}</b></template>
            </el-table-column>
            <el-table-column label="方式" width="120">
              <template #default="{row}"><el-tag size="small">{{ row.method === 'BANK_TRANSFER' ? '银行转账' : row.method }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="voucherNo" label="凭证号" />
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="应收账款" name="ar">
          <el-alert v-if="outstandingCount" type="warning" :closable="false" style="margin-bottom:12px">
            共 {{ outstandingCount }} 家客户有未回款，合计 ¥ {{ fmt10k(totalOutstanding) }}
          </el-alert>
          <el-table :data="receivables" size="small">
            <el-table-column prop="customerName" label="客户" min-width="180" />
            <el-table-column label="已开票" width="160" align="right">
              <template #default="{row}">¥ {{ Number(row.totalInvoiced).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column label="已回款" width="160" align="right">
              <template #default="{row}"><span style="color:var(--rms-c-success)">¥ {{ Number(row.totalPaid).toLocaleString() }}</span></template>
            </el-table-column>
            <el-table-column label="未回款" width="160" align="right">
              <template #default="{row}">
                <b :style="{color: row.outstanding > 0 ? 'var(--rms-c-danger)' : 'var(--rms-c-success)'}">¥ {{ Number(row.outstanding).toLocaleString() }}</b>
              </template>
            </el-table-column>
            <el-table-column label="回款进度" min-width="160">
              <template #default="{row}">
                <el-progress :percentage="row.totalInvoiced > 0 ? Math.min(100, row.totalPaid / row.totalInvoiced * 100) : 100" :color="row.outstanding > 0 ? 'var(--rms-c-warning)' : 'var(--rms-c-success)'" />
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="invoiceVisible" title="新建发票" width="560px">
      <el-form :model="invoiceForm" label-width="90px" :rules="invoiceRules" ref="invoiceFormRef">
        <el-form-item label="客户" prop="customerId">
          <el-select v-model="invoiceForm.customerId" filterable placeholder="选择客户" style="width:100%">
            <el-option v-for="c in customers" :key="c.id" :value="c.id" :label="c.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="发票类型">
          <el-radio-group v-model="invoiceForm.invoiceType">
            <el-radio value="NORMAL">普票</el-radio>
            <el-radio value="SPECIAL">专票</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="金额" prop="amount">
              <el-input-number v-model="invoiceForm.amount" :min="0" :precision="2" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="税率 %">
              <el-input-number v-model="invoiceForm.taxRate" :min="0" :max="100" :precision="2" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注"><el-input v-model="invoiceForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="invoiceVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitInvoice">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="paymentVisible" title="录入回款" width="560px">
      <el-form :model="paymentForm" label-width="90px" :rules="paymentRules" ref="paymentFormRef">
        <el-form-item label="客户" prop="customerId">
          <el-select v-model="paymentForm.customerId" filterable placeholder="选择客户" style="width:100%">
            <el-option v-for="c in customers" :key="c.id" :value="c.id" :label="c.name" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="金额" prop="amount">
              <el-input-number v-model="paymentForm.amount" :min="0" :precision="2" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="到账日期">
              <el-date-picker v-model="paymentForm.paidDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="方式">
              <el-select v-model="paymentForm.method" style="width:100%">
                <el-option value="BANK_TRANSFER" label="银行转账" />
                <el-option value="CASH" label="现金" />
                <el-option value="CHECK" label="支票" />
                <el-option value="OTHER" label="其他" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="凭证号"><el-input v-model="paymentForm.voucherNo" /></el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注"><el-input v-model="paymentForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="paymentVisible = false">取消</el-button>
        <el-button type="success" :loading="submitting" @click="submitPayment">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import http from '../api/http'
import { ElMessage } from 'element-plus'
const tab = ref('invoice'); const loading = ref(false); const submitting = ref(false)
const invoices = ref([]); const payments = ref([]); const receivables = ref([]); const customers = ref([])
const totalInvoiced = computed(() => receivables.value.reduce((s, x) => s + Number(x.totalInvoiced || 0), 0))
const totalPaid = computed(() => receivables.value.reduce((s, x) => s + Number(x.totalPaid || 0), 0))
const totalOutstanding = computed(() => receivables.value.reduce((s, x) => s + Number(x.outstanding || 0), 0))
const outstandingCount = computed(() => receivables.value.filter(x => x.outstanding > 0).length)
const paidPct = computed(() => totalInvoiced.value > 0 ? totalPaid.value / totalInvoiced.value * 100 : 0)
const fmt10k = v => (Number(v) / 10000).toFixed(1) + ' 万'
const statusLabel = s => ({ DRAFT: '草稿', ISSUED: '已开', VOID: '作废' }[s] || s)
const load = async () => {
  loading.value = true
  try {
    const [i, p, r, c] = await Promise.all([
      http.get('/finance/invoices', { params: { size: 50 } }),
      http.get('/finance/payments', { params: { size: 50 } }),
      http.get('/finance/receivables'),
      http.get('/customers', { params: { size: 200 } }),
    ])
    invoices.value = i.list; payments.value = p.list; receivables.value = r; customers.value = c.list
  } finally { loading.value = false }
}
const issue = async (id) => {
  await http.post(`/finance/invoices/${id}/issue`)
  ElMessage.success('开票成功'); load()
}

// ── Create Invoice ──
const invoiceVisible = ref(false); const invoiceFormRef = ref(null)
const invoiceForm = ref({ customerId: null, invoiceType: 'NORMAL', amount: 0, taxRate: 6, remark: '' })
const invoiceRules = {
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  amount: [{ required: true, message: '请输入金额', trigger: 'blur' }],
}
function openInvoiceForm() {
  invoiceForm.value = { customerId: null, invoiceType: 'NORMAL', amount: 0, taxRate: 6, remark: '' }
  invoiceVisible.value = true
}
async function submitInvoice() {
  await invoiceFormRef.value.validate()
  submitting.value = true
  try {
    await http.post('/finance/invoices', invoiceForm.value)
    ElMessage.success('发票已创建')
    invoiceVisible.value = false; await load(); tab.value = 'invoice'
  } finally { submitting.value = false }
}

// ── Record Payment ──
const paymentVisible = ref(false); const paymentFormRef = ref(null)
const paymentForm = ref({ customerId: null, amount: 0, paidDate: '', method: 'BANK_TRANSFER', voucherNo: '', remark: '' })
const paymentRules = {
  customerId: [{ required: true, message: '请选择客户', trigger: 'change' }],
  amount: [{ required: true, message: '请输入金额', trigger: 'blur' }],
}
function openPaymentForm() {
  paymentForm.value = { customerId: null, amount: 0, paidDate: '', method: 'BANK_TRANSFER', voucherNo: '', remark: '' }
  paymentVisible.value = true
}
async function submitPayment() {
  await paymentFormRef.value.validate()
  submitting.value = true
  try {
    await http.post('/finance/payments', paymentForm.value)
    ElMessage.success('回款已录入')
    paymentVisible.value = false; await load(); tab.value = 'payment'
  } finally { submitting.value = false }
}

onMounted(load)
</script>
