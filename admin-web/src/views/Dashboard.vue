<template>
  <div v-loading="loading">
    <h2>工作台 <el-tag type="info" size="small">客户管理</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">客户总数</div><div class="kpi-value">{{ total }}</div><div class="kpi-sub">其中 {{ withInstrumentsCount }} 家已录仪器</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">AMC 覆盖仪器</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ amcCoveredTotal }}</div><div class="kpi-sub">有 AMC 合同的在保仪器</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">维修质保中</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ repairWarrantyTotal }}</div><div class="kpi-sub">上次维修后的免费保修期</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">过保仪器</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ overdueTotal }}</div><div class="kpi-sub">需走合同流程</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <el-input v-model="keyword" placeholder="搜索客户名/信用代码" size="small" style="width:260px" @keyup.enter="load" clearable />
        <el-button type="primary" size="small" @click="load">搜索</el-button>
        <div class="spacer"></div>
        <el-button v-if="auth.canManage" type="primary" size="small" @click="openCreate"><el-icon><Plus /></el-icon>新增客户</el-button>
      </div>
      <el-table :data="list" size="small">
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column prop="name" label="客户名" min-width="200">
          <template #default="{row}">
            <span style="color:var(--rms-c-primary); cursor:pointer" @click.stop="goto(row)">{{ row.name }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="regionName" label="区域" width="90" />
        <el-table-column prop="industry" label="行业" width="110">
          <template #default="{row}"><el-tag size="small" type="info">{{ industryLabel(row.industry) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="仪器数" width="80" align="center">
          <template #default="{row}"><el-tag size="small">{{ row.instrumentCount || 0 }}</el-tag></template>
        </el-table-column>
        <el-table-column label="AMC / 维修质保 / 过保" width="180" align="center">
          <template #header>
            <el-tooltip effect="dark" placement="top">
              <template #content>
                <div style="line-height:1.6; font-size:12px; max-width:320px">
                  <b style="color:var(--rms-c-success)">AMC（包年维保）</b><br/>
                  已签包年维保合同，合同还在履约期内。合同期内客户报修都免费修。<br/><br/>
                  <b style="color:var(--rms-c-primary)">维修质保</b><br/>
                  没有包年维保，但最近一次上门维修后的保修期还没过。<br/>
                  举例：合同约定"修完管 6 个月"，那完工后 6 个月内同一台仪器再坏，还是免费。<br/><br/>
                  <b style="color:var(--rms-c-warning)">过保</b><br/>
                  既没在包年维保里，也不在维修后的保修期内——下次报修要单独签合同收费。
                </div>
              </template>
              <span>AMC / 维修质保 / 过保 <el-icon style="vertical-align:middle; color:var(--rms-c-text-weak)"><InfoFilled /></el-icon></span>
            </el-tooltip>
          </template>
          <template #default="{row}">
            <span style="color:var(--rms-c-success)">{{ row.inWarrantyCount || 0 }}</span>
            <span style="margin: 0 4px; color:var(--rms-c-text-placeholder)">/</span>
            <span style="color:var(--rms-c-primary)">{{ row.repairWarrantyCount || 0 }}</span>
            <span style="margin: 0 4px; color:var(--rms-c-text-placeholder)">/</span>
            <span :style="{color: row.overdueCount > 0 ? 'var(--rms-c-warning)' : 'var(--rms-c-text-weak)'}">{{ row.overdueCount || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="活跃合同" width="90" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="(row.activeContractCount || 0) > 0 ? 'success' : 'info'">{{ row.activeContractCount || 0 }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template #default="{row}"><el-button size="small" link type="primary" @click.stop="goto(row)">详情</el-button></template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="createVisible" title="新增客户" width="640px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="90px">
        <el-row :gutter="12">
          <el-col :span="24">
            <el-form-item label="客户名称" prop="name">
              <el-autocomplete
                v-model="form.name"
                :fetch-suggestions="fetchNameSuggestions"
                :trigger-on-focus="false"
                placeholder="输入企业名（缓存内会自动联想），未命中可点右侧「查询」调天眼查"
                value-key="name"
                style="width:100%"
                @select="onNameSelect"
                @blur="autoDerive"
                popper-class="enterprise-suggest">
                <template #append>
                  <el-button :loading="lookuping" @click="lookup"><el-icon><Search /></el-icon>查询</el-button>
                </template>
                <template #default="{ item }">
                  <div style="line-height:1.4; padding:4px 0">
                    <div style="font-weight:500">{{ item.name }}</div>
                    <div style="font-size:12px; color:var(--rms-c-text-weak)">
                      <span v-if="item.creditCode">{{ item.creditCode }}</span>
                      <span v-if="item.regLocation" style="margin-left:8px">· {{ item.regLocation }}</span>
                    </div>
                  </div>
                </template>
              </el-autocomplete>
              <div v-if="lookupHint" style="font-size:12px; margin-top:4px" :style="{color: lookupOk ? 'var(--rms-c-success)' : 'var(--rms-c-warning)'}">
                {{ lookupHint }}
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="简称">
              <el-input v-model="form.shortName" placeholder="自动生成，可编辑" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="信用代码">
              <el-input v-model="form.creditCode" placeholder="18 位统一社会信用代码" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="行业">
              <el-select v-model="form.industry" placeholder="请选择" style="width:100%">
                <el-option v-for="(label, val) in industryMap" :key="val" :value="val" :label="label" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="客户级别">
              <el-select v-model="form.customerLevel" placeholder="请选择" style="width:100%">
                <el-option value="PROVINCE" label="省级" />
                <el-option value="CITY" label="市级" />
                <el-option value="DISTRICT" label="区县" />
                <el-option value="OTHER" label="其他" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="区域代码">
              <el-input v-model="form.region" placeholder="如 440100" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="区域名称">
              <el-input v-model="form.regionName" placeholder="如 广州" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="地址">
              <el-input v-model="form.address" placeholder="单位详细地址" />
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
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()
const goto = (row) => router.push(`/customers/${row.id}`)
const list = ref([]); const total = ref(0); const keyword = ref(''); const loading = ref(false)
const withInstrumentsCount = computed(() => list.value.filter(x => (x.instrumentCount || 0) > 0).length)
const amcCoveredTotal = computed(() => list.value.reduce((s, x) => s + (x.inWarrantyCount || 0), 0))
const repairWarrantyTotal = computed(() => list.value.reduce((s, x) => s + (x.repairWarrantyCount || 0), 0))
const overdueTotal = computed(() => list.value.reduce((s, x) => s + (x.overdueCount || 0), 0))

const industryMap = {
  INSPECTION: '质检', CDC: '疾控', METROLOGY: '计量', AGRI: '农科',
  HOSPITAL: '医院', UNIVERSITY: '高校', OTHER: '其他',
}
const industryLabel = v => industryMap[v] || v || '—'

const load = async () => {
  loading.value = true
  try {
    const d = await http.get('/customers', { params: { page: 1, size: 50, keyword: keyword.value } })
    list.value = d.list; total.value = d.total
  } finally { loading.value = false }
}
onMounted(load)

const createVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const emptyForm = () => ({
  name: '', shortName: '', creditCode: '',
  industry: '', customerLevel: '',
  region: '', regionName: '',
  address: '', remark: '',
})
const form = ref(emptyForm())
const rules = {
  name: [{ required: true, message: '请输入客户名称', trigger: 'blur' }],
}
function openCreate() {
  form.value = emptyForm()
  lookupHint.value = ''; lookupOk.value = false
  createVisible.value = true
}
async function submit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    const id = await http.post('/customers', form.value)
    ElMessage.success('客户已创建')
    createVisible.value = false
    await load()
    router.push(`/customers/${id}`)
  } finally { submitting.value = false }
}

// ── 工商信息查询（天眼查） ────────────────────────────────
const lookuping = ref(false)
const lookupHint = ref('')
const lookupOk = ref(false)
async function lookup() {
  const kw = (form.value.name || '').trim()
  if (!kw) { ElMessage.warning('请先输入企业名称'); return }
  lookuping.value = true
  lookupHint.value = ''
  try {
    const data = await http.get('/external/enterprise/search', { params: { keyword: kw } })
    if (!data) {
      lookupOk.value = false
      lookupHint.value = '未查到，请核对全称或手动填写（部分事业单位/政府机关不在工商登记库内）'
      return
    }
    if (data.name) form.value.name = data.name
    if (data.creditCode) form.value.creditCode = data.creditCode
    if (data.regLocation) form.value.address = data.regLocation
    if (data.districtCode) form.value.region = data.districtCode
    if (data.city) form.value.regionName = data.city.replace(/市$/, '')
    form.value.shortName = deriveShortName(form.value.name)
    const lvl = deriveCustomerLevel(form.value.name)
    if (lvl) form.value.customerLevel = lvl
    const ind = deriveIndustry(form.value.name)
    if (ind) form.value.industry = ind
    lookupOk.value = true
    const extras = [data.legalPerson ? `法人：${data.legalPerson}` : '', data.regStatus ? `状态：${data.regStatus}` : '']
      .filter(Boolean).join(' · ')
    lookupHint.value = `已匹配 ${data.name}${extras ? ' · ' + extras : ''}`
  } catch (e) {
    lookupOk.value = false
    lookupHint.value = '查询失败：' + (e?.msg || e?.message || '未知错误')
  } finally { lookuping.value = false }
}

function deriveShortName(name) {
  if (!name) return ''
  let s = name
    .replace(/^(中华人民共和国|中国)/, '')
    .replace(/(省|自治区|自治州|自治县|市|县|区)/g, '')
    .replace(/(中心|股份有限公司|有限公司|有限责任公司)$/, '')
  if (s.length > 6) s = s.slice(0, 6)
  return s
}

function deriveCustomerLevel(name) {
  if (!name) return ''
  if (/^(中华人民共和国|国家|中央|全国)/.test(name)) return 'PROVINCE'
  if (/(省|自治区|特别行政区)/.test(name.slice(0, 6))) return 'PROVINCE'
  if (/市/.test(name.slice(0, 6))) return 'CITY'
  if (/(县|区)/.test(name.slice(0, 8))) return 'DISTRICT'
  return ''
}

function deriveIndustry(name) {
  if (!name) return ''
  if (/(质量监督|质量技术监督|质检|检验检测|检验检疫|产品质量检验|食品药品检验)/.test(name)) return 'INSPECTION'
  if (/(疾病预防控制|疾控|卫生防疫)/.test(name)) return 'CDC'
  if (/计量/.test(name)) return 'METROLOGY'
  if (/(农业科学|农科所|农科院|农业研究所|农业研究院)/.test(name)) return 'AGRI'
  if (/(大学|学院|高等专科学校)/.test(name)) return 'UNIVERSITY'
  if (/(医院|卫生院|卫生服务中心|保健院)/.test(name)) return 'HOSPITAL'
  return ''
}

function autoDerive() {
  const name = form.value.name
  if (!name) return
  if (!form.value.shortName)     form.value.shortName     = deriveShortName(name)
  if (!form.value.customerLevel) form.value.customerLevel = deriveCustomerLevel(name)
  if (!form.value.industry)      form.value.industry      = deriveIndustry(name)
}

let suggestAbort = null
function fetchNameSuggestions(queryString, cb) {
  const q = (queryString || '').trim()
  if (q.length < 1) { cb([]); return }
  if (suggestAbort) { try { suggestAbort.abort() } catch (_) {} }
  http.get('/external/enterprise/suggest', { params: { keyword: q, limit: 10 } })
    .then(list => cb(list || []))
    .catch(() => cb([]))
}
function onNameSelect(item) {
  if (!item) return
  form.value.name = item.name || form.value.name
  if (item.creditCode)   form.value.creditCode = item.creditCode
  if (item.regLocation)  form.value.address    = item.regLocation
  if (item.districtCode) form.value.region     = item.districtCode
  if (item.city)         form.value.regionName = item.city.replace(/市$/, '')
  form.value.shortName = deriveShortName(form.value.name)
  const lvl = deriveCustomerLevel(form.value.name); if (lvl) form.value.customerLevel = lvl
  const ind = deriveIndustry(form.value.name); if (ind) form.value.industry = ind
  lookupOk.value = true
  const extras = [item.legalPerson ? `法人：${item.legalPerson}` : '', item.regStatus ? `状态：${item.regStatus}` : '']
    .filter(Boolean).join(' · ')
  lookupHint.value = `已带入 ${item.name}${extras ? ' · ' + extras : ''}`
}
</script>
