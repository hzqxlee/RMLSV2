<template>
  <div v-loading="loading">
    <div style="display:flex; align-items:center; gap:12px; margin-bottom:10px">
      <el-button @click="$router.back()">← 返回</el-button>
      <h2 style="margin:0" v-if="d">{{ d.customer.name }} · 维保视图</h2>
      <el-tag v-if="d" type="success">履约中</el-tag>
    </div>

    <div v-if="d">
      <el-row :gutter="16" class="kpi-row">
        <el-col :span="6"><el-card>
          <div class="kpi-label">维保合同</div>
          <div class="kpi-value sm">{{ d.contract.contractNo }}</div>
          <div class="kpi-sub">{{ d.contract.startDate }} ~ {{ d.contract.endDate }} · 剩 {{ d.summary.daysLeft }} 天</div>
        </el-card></el-col>
        <el-col :span="6"><el-card>
          <div class="kpi-label">维保仪器</div>
          <div class="kpi-value">{{ d.summary.instrumentCount }}</div>
          <div class="kpi-sub">健康度均值 {{ d.summary.healthAvg }}</div>
        </el-card></el-col>
        <el-col :span="6"><el-card>
          <div class="kpi-label">本年度服务进度</div>
          <div class="kpi-value">{{ d.summary.inspDone + d.summary.pmDone }} / {{ d.summary.inspPlan + d.summary.pmPlan }}</div>
          <div class="kpi-sub">巡检 {{ d.summary.inspDone }} · PM {{ d.summary.pmDone }} · 维修 {{ d.summary.recentRepairs }}</div>
        </el-card></el-col>
        <el-col :span="6"><el-card>
          <div class="kpi-label">合同成本占比</div>
          <div class="kpi-value" :style="{color: d.summary.costPct >= 85 ? 'var(--rms-c-danger)' : 'var(--rms-c-primary)'}">{{ Number(d.summary.costPct).toFixed(0) }}%</div>
          <div class="kpi-sub">¥ {{ fmt10k(d.summary.costNow) }} / ¥ {{ fmt10k(d.summary.amount) }}</div>
        </el-card></el-col>
      </el-row>

      <!-- 仪器清单 -->
      <el-card style="margin-bottom:16px">
        <template #header>
          <span>维保仪器清单</span>
          <span style="float:right">
            <el-button size="small" :disabled="selectedInstruments.length === 0" @click="openPrintQr">
              <el-icon><Printer /></el-icon>批量打印二维码
              <el-tag v-if="selectedInstruments.length" size="small" style="margin-left:6px">{{ selectedInstruments.length }}</el-tag>
            </el-button>
            <el-button size="small" style="margin-left:6px">+ 发起巡检</el-button>
            <el-button size="small" style="margin-left:6px">+ 发起 PM</el-button>
          </span>
        </template>
        <el-table :data="d.instruments" size="small" ref="instrTableRef" @selection-change="rows => selectedInstruments = rows">
          <el-table-column type="selection" width="42" />
          <el-table-column label="仪器" min-width="200">
            <template #default="{row}">
              <div style="font-weight:500">{{ row.brand }} {{ row.model }}</div>
              <div style="font-size:12px; color:var(--rms-c-text-weak)">SN: {{ row.serialNo || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="category" label="类别" width="120" />
          <el-table-column label="二维码" width="120" align="center">
            <template #default="{row}">
              <el-tag size="small" :type="row.qrPrinted === 1 ? 'success' : 'warning'">
                {{ row.qrPrinted === 1 ? '已贴' : '未贴' }}
              </el-tag>
              <div style="font-size:11px; color:var(--rms-c-text-weak); margin-top:2px">{{ row.qrCode }}</div>
            </template>
          </el-table-column>
          <el-table-column label="健康度" width="80" align="center">
            <template #default="{row}">
              <el-tag size="small" :type="row.healthScore >= 80 ? 'success' : (row.healthScore >= 60 ? 'warning' : 'danger')">{{ row.healthScore }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="累计维修" width="90" align="center" prop="totalRepairs" />
          <el-table-column label="操作" width="120">
            <template #default="{row}">
              <el-button size="small" link type="primary" @click="$router.push(`/instruments/${row.id}`)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <!-- 二维码打印预览弹窗 -->
      <el-dialog v-model="printVisible" title="二维码批量打印" width="860px" top="5vh">
        <div style="margin-bottom:10px; display:flex; gap:10px; align-items:center">
          <span style="color:var(--rms-c-text-weak); font-size:13px">共 {{ qrTargets.length }} 张 · {{ d.customer.name }}</span>
          <div class="spacer"></div>
          <el-radio-group v-model="qrSize" size="small">
            <el-radio-button value="small">小 40×40mm</el-radio-button>
            <el-radio-button value="medium">中 60×60mm</el-radio-button>
            <el-radio-button value="large">大 80×80mm</el-radio-button>
          </el-radio-group>
          <el-button size="small" type="primary" @click="doPrint"><el-icon><Printer /></el-icon>打印</el-button>
          <el-button size="small" type="success" :loading="marking" @click="markPrinted">标记已贴</el-button>
        </div>
        <div id="qr-print-area" :class="['qr-grid', 'qr-' + qrSize]">
          <div v-for="t in qrTargets" :key="t.id" class="qr-cell">
            <img :src="t.dataUrl" :alt="t.qrCode" />
            <div class="qr-meta">
              <div class="qr-brand">{{ t.brand }} {{ t.model }}</div>
              <div class="qr-sub">SN: {{ t.serialNo || '—' }}</div>
              <div class="qr-code">{{ t.qrCode }}</div>
              <div class="qr-owner">{{ d.customer.shortName || d.customer.name }}</div>
            </div>
          </div>
        </div>
      </el-dialog>

      <!-- 成本台账 -->
      <el-row :gutter="16" style="margin-bottom:16px">
        <el-col :span="8">
          <el-card>
            <template #header><span>💰 成本总览 <el-tag size="small" class="ai-badge">AI 预测</el-tag></span></template>
            <div class="cost-row"><span>合同金额</span><b>¥ {{ fmt(d.summary.amount) }}</b></div>
            <div class="cost-row"><span>已发生成本</span><b style="color:var(--rms-c-primary)">¥ {{ fmt(d.summary.costNow) }}</b></div>
            <el-progress :percentage="Math.min(100, Number(d.summary.costPct))" :color="Number(d.summary.costPct) >= 85 ? 'var(--rms-c-danger)' : 'var(--rms-c-primary)'" style="margin:10px 0" />
            <div class="cost-row"><span>AI 预测年末总成本</span><b>¥ {{ fmt(predictedCost) }}</b></div>
            <div class="cost-row"><span>预计毛利</span><b :style="{color: Number(d.summary.forecastPct) < 0 ? 'var(--rms-c-danger)' : 'var(--rms-c-success)'}">¥ {{ fmt(d.summary.forecastProfit) }} · {{ Number(d.summary.forecastPct).toFixed(1) }}%</b></div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header><span>成本结构</span></template>
            <div v-for="(c, i) in costStructRows" :key="i" style="margin-bottom:10px">
              <div style="display:flex; justify-content:space-between; font-size:13px; margin-bottom:4px">
                <span>{{ c.label }}</span><span style="color:var(--rms-c-text-sub)"><b>¥ {{ fmt(c.value) }}</b> · {{ c.pct }}%</span>
              </div>
              <el-progress :percentage="c.pct" :color="c.color" :show-text="false" />
            </div>
            <div class="cost-row total"><span>我方总支出</span><b style="color:var(--rms-c-danger)">¥ {{ fmt(d.summary.costNow) }}</b></div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header><span>月度成本趋势</span></template>
            <div class="chart-bar-area">
              <div v-for="m in d.monthlyTrend" :key="m.month" class="bar-col">
                <div style="font-size:11px; color:var(--rms-c-text-sub); height:14px">{{ Number(m.cost) > 0 ? '¥' + (Number(m.cost)/1000).toFixed(0) + 'k' : '' }}</div>
                <div class="bar" :style="{height: Math.max(4, Number(m.cost) / maxMonth * 140) + 'px'}"></div>
                <div style="font-size:11px; color:var(--rms-c-text-weak)">{{ m.month.slice(-2) }}月</div>
              </div>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <el-row :gutter="16" style="margin-bottom:16px">
        <el-col :span="14">
          <el-card>
            <template #header><span>按仪器成本分摊 <el-tag size="small" type="warning">TOP 烧钱仪器</el-tag></span></template>
            <el-table :data="d.costByInstrument" size="small">
              <el-table-column label="仪器">
                <template #default="{row}">
                  <div style="font-weight:500">{{ row.label }}</div>
                  <div style="font-size:11px; color:var(--rms-c-text-weak)">{{ row.sn }}</div>
                </template>
              </el-table-column>
              <el-table-column prop="repairs" label="维修次数" width="90" align="center" />
              <el-table-column label="合计成本" width="120" align="right">
                <template #default="{row}">
                  <span :style="{color: row.totalCost >= 500 ? 'var(--rms-c-danger)' : (row.totalCost >= 100 ? 'var(--rms-c-warning)' : 'var(--rms-c-text-sub)'), fontWeight: 600}">¥ {{ fmt(row.totalCost) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="占比" width="120">
                <template #default="{row}">
                  <el-progress :percentage="Math.min(100, Number(row.totalCost) / Math.max(1, Number(d.summary.costNow)) * 100)" :show-text="false" />
                </template>
              </el-table-column>
            </el-table>
          </el-card>
        </el-col>
        <el-col :span="10">
          <el-card>
            <template #header><span>工程师工时投入</span></template>
            <el-table :data="d.engineerHours" size="small">
              <el-table-column label="工程师">
                <template #default="{row}">
                  {{ row.name }}
                  <el-tag v-if="row.outsourced" size="small" type="danger" style="margin-left:4px">外协</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="tasks" label="任务" width="70" align="center" />
              <el-table-column label="工时" width="80" align="right">
                <template #default="{row}">{{ Number(row.hours).toFixed(1) }}h</template>
              </el-table-column>
              <el-table-column label="人工成本" width="110" align="right">
                <template #default="{row}"><b>¥ {{ fmt(row.cost) }}</b></template>
              </el-table-column>
            </el-table>
          </el-card>
        </el-col>
      </el-row>

      <el-card>
        <template #header><span>最近维保服务时间线</span></template>
        <el-timeline>
          <el-timeline-item v-for="t in d.recentTasks" :key="t.id" :timestamp="fmtDate(t.createdAt)" :type="t.taskType === 'REPAIR' ? 'danger' : (t.taskType === 'PM' ? 'success' : 'primary')">
            <el-tag size="small">{{ typeLabel(t.taskType) }}</el-tag>
            {{ t.faultDesc }}
            <span style="color:var(--rms-c-text-weak); margin-left:6px">· {{ statusLabel(t.status) }}</span>
          </el-timeline-item>
        </el-timeline>
      </el-card>
    </div>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Printer } from '@element-plus/icons-vue'
import QRCode from 'qrcode'
import http from '../api/http'
const route = useRoute()
const d = ref(null); const loading = ref(false)

// ── 批量二维码打印 ─────────────────────────────────────────
const selectedInstruments = ref([])
const printVisible = ref(false)
const qrTargets = ref([])
const qrSize = ref('medium')
const marking = ref(false)

async function openPrintQr() {
  const rows = selectedInstruments.value
  if (!rows.length) { ElMessage.warning('请先勾选仪器'); return }
  const targets = []
  for (const r of rows) {
    const dataUrl = await QRCode.toDataURL(r.qrCode, { width: 320, margin: 1 })
    targets.push({ ...r, dataUrl })
  }
  qrTargets.value = targets
  printVisible.value = true
}

function doPrint() {
  const node = document.getElementById('qr-print-area')
  if (!node) return
  const html = node.outerHTML
  const style = `
    @page { size: A4; margin: 8mm; }
    body { font-family: -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif; margin: 0; }
    .qr-grid { display: grid; gap: 6mm; }
    .qr-small  { grid-template-columns: repeat(4, 1fr); }
    .qr-medium { grid-template-columns: repeat(3, 1fr); }
    .qr-large  { grid-template-columns: repeat(2, 1fr); }
    .qr-cell { border: 1px dashed #999; padding: 4mm; display: flex; align-items: center; gap: 4mm; page-break-inside: avoid; }
    .qr-cell img { width: 40mm; height: 40mm; flex: 0 0 auto; }
    .qr-medium .qr-cell img { width: 50mm; height: 50mm; }
    .qr-large .qr-cell img { width: 65mm; height: 65mm; }
    .qr-meta { flex: 1; min-width: 0; overflow: hidden; }
    .qr-brand { font-weight: 600; font-size: 14px; margin-bottom: 2mm; }
    .qr-sub { font-size: 11px; color: #555; margin-bottom: 1mm; }
    .qr-code { font-family: monospace; font-size: 12px; color: #000; margin-bottom: 1mm; }
    .qr-owner { font-size: 11px; color: #888; }
  `
  const w = window.open('', '_blank', 'width=900,height=700')
  w.document.write(`<!DOCTYPE html><html><head><title>二维码打印</title><style>${style}</style></head><body>${html}</body></html>`)
  w.document.close()
  w.focus()
  setTimeout(() => { w.print(); w.close() }, 250)
}

async function markPrinted() {
  if (!qrTargets.value.length) return
  marking.value = true
  try {
    await http.post('/instruments/batch-mark-qr-printed', { ids: qrTargets.value.map(t => t.id) })
    ElMessage.success(`已标记 ${qrTargets.value.length} 台为「已贴」`)
    // 刷新仪器状态
    d.value = await http.get(`/amc-customers/${route.params.id}`)
    printVisible.value = false
  } finally { marking.value = false }
}
const fmt = v => Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const fmt10k = v => (Number(v || 0) / 10000).toFixed(1) + '万'
const fmtDate = iso => iso ? new Date(iso).toLocaleString('zh-CN') : ''
const typeLabel = t => ({ REPAIR: '维修', INSPECTION: '巡检', PM: 'PM', RELOCATION: '搬迁' }[t] || t)
const statusLabel = s => ({ NEW: '新建', DISPATCHED: '已派', ONSITE: '到场', DIAGNOSED: '诊断', REPAIRING: '维修中', DONE: '完工', VERIFIED: '已验', CLOSED: '已关' }[s] || s)

const costStructRows = computed(() => {
  if (!d.value) return []
  const s = d.value.costStructure
  const total = Math.max(1, Number(s.totalCost))
  return [
    { label: '配件（我方承担）', value: s.partsCost, pct: Number((Number(s.partsCost) / total * 100).toFixed(1)), color: 'var(--rms-c-primary)' },
    { label: '工时成本', value: s.laborCost, pct: Number((Number(s.laborCost) / total * 100).toFixed(1)), color: 'var(--rms-c-success)' },
    { label: '差旅', value: s.expenseCost, pct: Number((Number(s.expenseCost) / total * 100).toFixed(1)), color: 'var(--rms-c-warning)' },
  ]
})
const maxMonth = computed(() => {
  if (!d.value || !d.value.monthlyTrend.length) return 1
  return Math.max(1, ...d.value.monthlyTrend.map(m => Number(m.cost)))
})
const predictedCost = computed(() => {
  if (!d.value) return 0
  const costNow = Number(d.value.summary.costNow)
  const pct = Number(d.value.summary.costPct) || 1
  return (costNow / Math.max(1, pct) * 100).toFixed(2)
})
onMounted(async () => {
  loading.value = true
  try { d.value = await http.get(`/amc-customers/${route.params.id}`) } finally { loading.value = false }
})
</script>
<style>
.cost-row { display: flex; justify-content: space-between; padding: 6px 0; font-size: 13px; }
.cost-row.total { border-top: 2px solid var(--rms-c-border); margin-top: 6px; padding-top: 10px; font-size: 14px; }
.ai-badge { background: linear-gradient(135deg, #722ed1, #1890ff) !important; color: #fff !important; border: 0 !important; }
.chart-bar-area { display: flex; align-items: end; gap: 6px; height: 180px; padding: 10px 0; border-bottom: 1px solid var(--rms-c-border); }
.bar-col { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px; }
.bar { width: 80%; background: linear-gradient(to top, #1890ff, #36cfc9); border-radius: 2px 2px 0 0; min-height: 4px; }
.qr-grid { display: grid; gap: 12px; max-height: 65vh; overflow-y: auto; padding: 4px; }
.qr-small  { grid-template-columns: repeat(4, 1fr); }
.qr-medium { grid-template-columns: repeat(3, 1fr); }
.qr-large  { grid-template-columns: repeat(2, 1fr); }
.qr-cell { border: 1px dashed var(--rms-c-text-placeholder); padding: 10px; display: flex; align-items: center; gap: 10px; background: var(--rms-c-bg-card); }
.qr-cell img { width: 80px; height: 80px; flex: 0 0 auto; }
.qr-medium .qr-cell img { width: 100px; height: 100px; }
.qr-large  .qr-cell img { width: 130px; height: 130px; }
.qr-meta { flex: 1; min-width: 0; overflow: hidden; }
.qr-brand { font-weight: 600; font-size: 13px; margin-bottom: 4px; }
.qr-sub { font-size: 11px; color: var(--rms-c-text-weak); margin-bottom: 2px; }
.qr-code { font-family: monospace; font-size: 12px; color: #000; margin-bottom: 2px; }
.qr-owner { font-size: 11px; color: var(--rms-c-text-weak); }
</style>
