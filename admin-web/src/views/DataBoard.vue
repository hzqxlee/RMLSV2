<template>
  <div v-loading="loading">
    <h2>
      数据看板 <el-tag type="info" size="small">仪器 · 合同 · 趋势</el-tag>
      <div style="margin-left:auto; display:flex; gap:8px">
        <el-button size="small" @click="$router.push('/instruments')">全部仪器</el-button>
        <el-button size="small" @click="$router.push('/contracts')">全部合同</el-button>
      </div>
    </h2>

    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">仪器总数</div>
          <div class="kpi-value">{{ kpi.instrumentTotal || 0 }}</div>
          <div class="kpi-sub">总覆盖率 {{ pct(kpi.coveredRate) }}（AMC+质保）</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">AMC 覆盖</div>
          <div class="kpi-value" style="color:var(--rms-c-success)">{{ kpi.amcCoveredCount || 0 }}</div>
          <div class="kpi-sub">AMC 覆盖率 {{ pct(kpi.amcCoveredRate) }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">维修质保中</div>
          <div class="kpi-value" style="color:var(--rms-c-primary)">{{ kpi.repairWarrantyCount || 0 }}</div>
          <div class="kpi-sub">不含 AMC；过保 {{ uncoveredInstrumentCount }} 台</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">活跃合同 / 本年签约</div>
          <div class="kpi-value" style="color:var(--rms-c-success)">{{ kpi.activeContractCount || 0 }}</div>
          <div class="kpi-sub">¥ {{ fmtAmount(kpi.activeContractAmount) }} · {{ currentYear }} 新签 ¥ {{ fmtAmount(kpi.contractAmountYtd) }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" style="margin-bottom:16px">
      <el-col :span="8">
        <el-card>
          <template #header>合同类型占比（履约中）</template>
          <v-chart v-if="typePieOption" :option="typePieOption" autoresize style="height:260px" />
          <el-empty v-else description="暂无合同" :image-size="60" />
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card>
          <template #header>仪器健康度分布</template>
          <v-chart v-if="healthBarOption" :option="healthBarOption" autoresize style="height:260px" />
          <el-empty v-else description="暂无仪器" :image-size="60" />
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card>
          <template #header>12 个月合同趋势</template>
          <v-chart v-if="trendLineOption" :option="trendLineOption" autoresize style="height:260px" />
          <el-empty v-else description="暂无数据" :image-size="60" />
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :span="8">
        <el-card>
          <template #header>
            <span>30 天内到期合同</span>
            <el-tag v-if="expiringContracts.length > 0" size="small" type="warning" style="float:right">{{ expiringContracts.length }}</el-tag>
          </template>
          <el-empty v-if="expiringContracts.length === 0" description="近 30 天无到期合同" :image-size="60" />
          <div v-else class="action-list">
            <div v-for="c in expiringContracts" :key="c.id" class="action-item" @click="$router.push(`/contracts/${c.id}`)">
              <div class="action-line">
                <span class="action-title">{{ c.contractNo }}</span>
                <el-tag size="small" :type="typeTag(c.contractType)">{{ typeLabel(c.contractType) }}</el-tag>
              </div>
              <div class="action-sub">
                <span>{{ c.customerName }}</span>
                <span :style="{ color: c.daysLeft <= 7 ? 'var(--rms-c-danger)' : 'var(--rms-c-warning)', marginLeft: 'auto' }">
                  {{ c.daysLeft }} 天后到期
                </span>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card>
          <template #header>
            <span>健康度 &lt; 60 的仪器</span>
            <el-tag v-if="lowHealthInstruments.length > 0" size="small" type="danger" style="float:right">{{ lowHealthInstruments.length }}</el-tag>
          </template>
          <el-empty v-if="lowHealthInstruments.length === 0" description="所有仪器健康良好" :image-size="60" />
          <div v-else class="action-list">
            <div v-for="i in lowHealthInstruments" :key="i.id" class="action-item" @click="$router.push(`/instruments/${i.id}`)">
              <div class="action-line">
                <span class="action-title">{{ i.brand }} {{ i.model }}</span>
                <el-tag size="small" type="danger">{{ i.healthScore }}</el-tag>
              </div>
              <div class="action-sub">
                <span>{{ i.customerName }}</span>
                <span style="color:var(--rms-c-text-weak); margin-left:auto">{{ i.qrCode }}</span>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card>
          <template #header>
            <span>有仪器但无活跃合同</span>
            <el-tag v-if="uncoveredCustomers.length > 0" size="small" type="info" style="float:right">{{ uncoveredCustomers.length }}</el-tag>
          </template>
          <el-empty v-if="uncoveredCustomers.length === 0" description="所有客户都有活跃合同" :image-size="60" />
          <div v-else class="action-list">
            <div v-for="c in uncoveredCustomers" :key="c.id" class="action-item" @click="$router.push(`/customers/${c.id}`)">
              <div class="action-line">
                <span class="action-title">{{ c.shortName || c.name }}</span>
                <el-tag size="small">{{ c.instrumentCount }} 台</el-tag>
              </div>
              <div class="action-sub">
                <span>{{ c.regionName || '—' }} · {{ industryLabel(c.industry) }}</span>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { PieChart, BarChart, LineChart } from 'echarts/charts'
import { TitleComponent, TooltipComponent, LegendComponent, GridComponent } from 'echarts/components'
import VChart from 'vue-echarts'
import http from '../api/http'

use([CanvasRenderer, PieChart, BarChart, LineChart, TitleComponent, TooltipComponent, LegendComponent, GridComponent])

const loading = ref(false)
const kpi = ref({})
const contractByType = ref([])
const instrumentHealth = ref([])
const monthlyTrend = ref([])
const expiringContracts = ref([])
const lowHealthInstruments = ref([])
const uncoveredCustomers = ref([])

const currentYear = new Date().getFullYear()

const load = async () => {
  loading.value = true
  try {
    const d = await http.get('/stats/dashboard')
    kpi.value = d.kpi || {}
    contractByType.value = d.contractByType || []
    instrumentHealth.value = d.instrumentHealth || []
    monthlyTrend.value = d.monthlyTrend || []
    expiringContracts.value = d.expiringContracts || []
    lowHealthInstruments.value = d.lowHealthInstruments || []
    uncoveredCustomers.value = d.uncoveredCustomers || []
  } finally { loading.value = false }
}
onMounted(load)

const pct = v => v == null ? '—' : `${(Number(v) * 100).toFixed(1)}%`
const fmtAmount = a => a == null ? '0.00' : Number(a).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const uncoveredInstrumentCount = computed(() => Math.max(0,
  (kpi.value.instrumentTotal || 0) - (kpi.value.coveredCount || 0)))

const typeLabelMap = { AMC: '年保', REPAIR: '维修', RELOCATION: '搬迁' }
const typeLabel = t => typeLabelMap[t] || t || '—'
const typeTag = t => ({ AMC: 'success', REPAIR: 'warning', RELOCATION: 'info' }[t] || '')

const industryMap = {
  INSPECTION: '质检', CDC: '疾控', METROLOGY: '计量', AGRI: '农科',
  HOSPITAL: '医院', UNIVERSITY: '高校', OTHER: '其他',
}
const industryLabel = v => industryMap[v] || v || '—'

const typePieOption = computed(() => {
  const data = contractByType.value
    .filter(t => Number(t.amount) > 0)
    .map(t => ({ name: typeLabelMap[t.type] || t.type, value: Number(t.amount) }))
  if (data.length === 0) return null
  return {
    tooltip: { trigger: 'item', formatter: p => `${p.name}<br/>¥ ${fmtAmount(p.value)} (${p.percent}%)` },
    legend: { bottom: 0, textStyle: { fontSize: 12 } },
    color: ['var(--rms-c-success)', 'var(--rms-c-warning)', 'var(--rms-c-text-weak)'],
    series: [{
      type: 'pie',
      radius: ['45%', '70%'],
      avoidLabelOverlap: true,
      label: { show: true, formatter: '{b}\n{d}%', fontSize: 11 },
      data,
    }],
  }
})

const healthBarOption = computed(() => {
  const bandLabel = { HEALTHY: '健康 ≥80', WARN: '亚健康 60-79', CRITICAL: '需维修 <60' }
  const bandColor = { HEALTHY: 'var(--rms-c-success)', WARN: 'var(--rms-c-warning)', CRITICAL: 'var(--rms-c-danger)' }
  const data = instrumentHealth.value
  if (data.length === 0 || data.every(d => Number(d.count) === 0)) return null
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { top: 16, right: 16, bottom: 28, left: 40 },
    xAxis: { type: 'category', data: data.map(d => bandLabel[d.band] || d.band), axisLabel: { fontSize: 11 } },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{
      type: 'bar',
      data: data.map(d => ({ value: Number(d.count), itemStyle: { color: bandColor[d.band] || 'var(--rms-c-text-weak)' } })),
      barWidth: '50%',
      label: { show: true, position: 'top', fontSize: 11 },
    }],
  }
})

const trendLineOption = computed(() => {
  const data = monthlyTrend.value
  if (data.length === 0) return null
  return {
    tooltip: { trigger: 'axis' },
    legend: { bottom: 0, textStyle: { fontSize: 12 } },
    grid: { top: 16, right: 16, bottom: 40, left: 40 },
    xAxis: { type: 'category', data: data.map(d => d.month.slice(5)), axisLabel: { fontSize: 11 } },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      {
        name: '新签',
        type: 'line',
        smooth: true,
        data: data.map(d => Number(d.signed)),
        itemStyle: { color: 'var(--rms-c-success)' },
        areaStyle: { opacity: 0.15 },
      },
      {
        name: '到期',
        type: 'line',
        smooth: true,
        data: data.map(d => Number(d.expiring)),
        itemStyle: { color: 'var(--rms-c-warning)' },
      },
    ],
  }
})
</script>

<style scoped>
.action-list { max-height: 340px; overflow-y: auto; }
.action-item {
  padding: 10px 4px;
  border-bottom: 1px dashed var(--rms-c-border);
  cursor: pointer;
  transition: background 0.15s;
}
.action-item:last-child { border-bottom: 0; }
.action-item:hover { background: var(--rms-c-active-bg); }
.action-line {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  font-size: var(--rms-font-base);
  font-weight: var(--rms-fw-medium);
  color: var(--rms-c-text);
}
.action-title {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.action-sub {
  display: flex;
  gap: 8px;
  font-size: var(--rms-font-sm);
  color: var(--rms-c-text-weak);
  margin-top: 4px;
}
</style>
