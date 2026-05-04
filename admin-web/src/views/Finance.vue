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
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import http from '../api/http'
import { ElMessage } from 'element-plus'
const tab = ref('invoice'); const loading = ref(false)
const invoices = ref([]); const payments = ref([]); const receivables = ref([])
const totalInvoiced = computed(() => invoices.value.reduce((s, x) => s + Number(x.totalAmount || 0), 0))
const totalPaid = computed(() => payments.value.reduce((s, x) => s + Number(x.amount || 0), 0))
const totalOutstanding = computed(() => receivables.value.reduce((s, x) => s + Number(x.outstanding || 0), 0))
const outstandingCount = computed(() => receivables.value.filter(x => x.outstanding > 0).length)
const paidPct = computed(() => totalInvoiced.value > 0 ? totalPaid.value / totalInvoiced.value * 100 : 0)
const fmt10k = v => (Number(v) / 10000).toFixed(1) + ' 万'
const statusLabel = s => ({ DRAFT: '草稿', ISSUED: '已开', VOID: '作废' }[s] || s)
const load = async () => {
  loading.value = true
  try {
    const i = await http.get('/finance/invoices', { params: { size: 50 } })
    invoices.value = i.list
    const p = await http.get('/finance/payments', { params: { size: 50 } })
    payments.value = p.list
    receivables.value = await http.get('/finance/receivables')
  } finally { loading.value = false }
}
const issue = async (id) => {
  await http.post(`/finance/invoices/${id}/issue`, { invoiceNo: 'INV' + Date.now() })
  ElMessage.success('开票成功'); load()
}
onMounted(load)
</script>
