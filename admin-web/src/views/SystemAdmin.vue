<template>
  <div v-loading="loading">
    <h2>系统管理 <el-tag type="info" size="small">字典 · 参数 · 合同 · 审计</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="8"><el-card><div class="kpi-label">字典项</div><div class="kpi-value">{{ dicts.length }}</div></el-card></el-col>
      <el-col :span="8"><el-card><div class="kpi-label">系统参数</div><div class="kpi-value">{{ params.length }}</div></el-card></el-col>
      <el-col :span="8"><el-card><div class="kpi-label">合同模板</div><div class="kpi-value">{{ templates.length }}</div><div class="kpi-sub">内置 {{ builtinCount }} · 自定义 {{ customCount }}</div></el-card></el-col>
    </el-row>
    <el-card>
      <el-tabs v-model="tab">
        <el-tab-pane label="字典管理" name="dict">
          <el-table :data="dicts" size="small">
            <el-table-column prop="typeCode" label="类型" width="160"><template #default="{row}"><el-tag size="small" type="info">{{ row.typeCode }}</el-tag></template></el-table-column>
            <el-table-column prop="itemValue" label="值" width="160" />
            <el-table-column prop="label" label="显示名" />
            <el-table-column prop="sortNo" label="排序" width="80" align="center" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="系统参数" name="params">
          <el-table :data="params" size="small">
            <el-table-column prop="paramKey" label="键" width="280" />
            <el-table-column prop="paramValue" label="值" width="240" />
            <el-table-column prop="valueType" label="类型" width="100"><template #default="{row}"><el-tag size="small">{{ row.valueType }}</el-tag></template></el-table-column>
            <el-table-column prop="description" label="说明" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="合同配置" name="contract">
          <!-- 乙方公司信息 -->
          <el-card shadow="never" style="margin-bottom:16px">
            <template #header>
              <span style="font-weight:500">我方（乙方）公司信息</span>
              <span style="margin-left:8px; font-size:12px; color:var(--rms-c-text-weak)">合同 Word 初稿里的乙方信息来源</span>
              <el-button size="small" type="primary" style="float:right" :loading="savingParty" @click="savePartyB">保存</el-button>
            </template>
            <el-form :model="partyB" label-width="130px" style="max-width:700px">
              <el-form-item label="公司全称"><el-input v-model="partyB['party_b.name']" /></el-form-item>
              <el-form-item label="统一社会信用代码"><el-input v-model="partyB['party_b.credit_code']" /></el-form-item>
              <el-form-item label="注册地址"><el-input v-model="partyB['party_b.address']" /></el-form-item>
              <el-form-item label="法定代表人"><el-input v-model="partyB['party_b.legal_person']" /></el-form-item>
              <el-form-item label="联系电话"><el-input v-model="partyB['party_b.contact_phone']" /></el-form-item>
              <el-form-item label="开户行/账号"><el-input v-model="partyB['party_b.bank_info']" type="textarea" :rows="2" placeholder="例：中国工商银行XX支行 · 1234567890123" /></el-form-item>
            </el-form>
          </el-card>

          <!-- 合同模板 -->
          <el-card shadow="never">
            <template #header>
              <span style="font-weight:500">合同模板</span>
              <span style="margin-left:8px; font-size:12px; color:var(--rms-c-text-weak)">内置模板只读，可新增或禁用自定义模板</span>
              <el-button size="small" type="primary" style="float:right" @click="openTemplateDialog()"><el-icon><Plus /></el-icon>新增模板</el-button>
            </template>
            <el-table :data="templates" size="small">
              <el-table-column prop="id" label="ID" width="60" />
              <el-table-column prop="name" label="模板名" min-width="180" />
              <el-table-column label="合同类型" width="110">
                <template #default="{row}">
                  <el-tag size="small" :type="row.contractType === 'AMC' ? 'success' : (row.contractType === 'REPAIR' ? 'warning' : 'info')">
                    {{ typeLabel(row.contractType) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="description" label="说明" show-overflow-tooltip min-width="220" />
              <el-table-column label="来源" width="90" align="center">
                <template #default="{row}">
                  <el-tag size="small" :type="row.isBuiltin === 1 ? 'info' : 'success'">{{ row.isBuiltin === 1 ? '内置' : '自定义' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="160" align="center">
                <template #default="{row}">
                  <el-button size="small" link type="primary" @click="openTemplateDialog(row)">{{ row.isBuiltin === 1 ? '查看' : '编辑' }}</el-button>
                  <el-button v-if="row.isBuiltin !== 1" size="small" link type="danger" @click="deleteTemplate(row)">禁用</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-card>
        </el-tab-pane>

        <el-tab-pane label="审计日志" name="audit">
          <el-table :data="audits" size="small">
            <el-table-column prop="createdAt" label="时间" width="170" />
            <el-table-column prop="username" label="用户" width="100" />
            <el-table-column prop="action" label="动作" width="200"><template #default="{row}"><el-tag size="small" type="info">{{ row.action }}</el-tag></template></el-table-column>
            <el-table-column prop="targetType" label="对象" width="140" />
            <el-table-column prop="targetId" label="对象ID" width="80" />
            <el-table-column prop="detail" label="详情" show-overflow-tooltip />
            <el-table-column prop="ip" label="IP" width="120" />
          </el-table>
        </el-tab-pane>

      </el-tabs>
    </el-card>

    <!-- 模板编辑弹窗 -->
    <el-dialog v-model="tplVisible" :title="tplDialogTitle" width="680px">
      <el-form :model="tplForm" label-width="100px" :rules="tplRules" ref="tplFormRef">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="模板名称" prop="name">
              <el-input v-model="tplForm.name" :disabled="tplReadonly" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="合同类型" prop="contractType">
              <el-select v-model="tplForm.contractType" :disabled="tplReadonly" style="width:100%">
                <el-option value="AMC" label="包年维保" />
                <el-option value="REPAIR" label="按次维修" />
                <el-option value="RELOCATION" label="搬迁" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="说明">
              <el-input v-model="tplForm.description" :disabled="tplReadonly" placeholder="一句话描述这个模板的适用场景" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="默认付款条款">
              <el-input v-model="tplForm.paymentTermsDefault" :disabled="tplReadonly" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="服务范围">
              <el-input v-model="tplForm.serviceScope" :disabled="tplReadonly" type="textarea" :rows="8" placeholder="每行一条，会在 Word 里作为独立段落输出" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="tplVisible = false">{{ tplReadonly ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!tplReadonly" type="primary" :loading="tplSaving" @click="saveTemplate">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import http from '../api/http'
import { contractTypeLabel } from '../constants/status'

const tab = ref('dict'); const loading = ref(false)
const dicts = ref([]); const params = ref([]); const audits = ref([])
const templates = ref([])
const builtinCount = computed(() => templates.value.filter(t => t.isBuiltin === 1).length)
const customCount  = computed(() => templates.value.filter(t => t.isBuiltin !== 1).length)
const typeLabel = contractTypeLabel

// ── 乙方公司信息 ──────────────────────────────────────────
const partyB = ref({
  'party_b.name': '', 'party_b.credit_code': '', 'party_b.address': '',
  'party_b.legal_person': '', 'party_b.contact_phone': '', 'party_b.bank_info': '',
})
const savingParty = ref(false)
function syncPartyBFromParams() {
  const m = Object.fromEntries(params.value.map(p => [p.paramKey, p.paramValue]))
  for (const k of Object.keys(partyB.value)) partyB.value[k] = m[k] || ''
}
async function savePartyB() {
  savingParty.value = true
  try {
    for (const [k, v] of Object.entries(partyB.value)) {
      await http.post(`/admin/params/${encodeURIComponent(k)}`, { value: v })
    }
    ElMessage.success('乙方信息已保存')
    await loadParams()
  } finally { savingParty.value = false }
}

// ── 合同模板 CRUD ─────────────────────────────────────────
const tplVisible = ref(false)
const tplSaving = ref(false)
const tplReadonly = ref(false)
const tplFormRef = ref(null)
const tplForm = ref(emptyTpl())
function emptyTpl() {
  return { id: null, name: '', contractType: 'AMC', description: '', paymentTermsDefault: '', serviceScope: '', isBuiltin: 0 }
}
const tplRules = {
  name:         [{ required: true, message: '请输入模板名称', trigger: 'blur' }],
  contractType: [{ required: true, message: '请选择合同类型', trigger: 'change' }],
}
const tplDialogTitle = computed(() =>
  tplReadonly.value ? `查看模板 · ${tplForm.value.name}` :
  tplForm.value.id ? `编辑模板 · ${tplForm.value.name}` : '新增合同模板'
)

function openTemplateDialog(row) {
  if (row) {
    tplForm.value = { ...row }
    tplReadonly.value = row.isBuiltin === 1
  } else {
    tplForm.value = emptyTpl()
    tplReadonly.value = false
  }
  tplVisible.value = true
}
async function saveTemplate() {
  await tplFormRef.value.validate()
  tplSaving.value = true
  try {
    if (tplForm.value.id) {
      await http.put(`/contract-templates/${tplForm.value.id}`, tplForm.value)
      ElMessage.success('已更新')
    } else {
      await http.post('/contract-templates', tplForm.value)
      ElMessage.success('已创建')
    }
    tplVisible.value = false
    await loadTemplates()
  } finally { tplSaving.value = false }
}
async function deleteTemplate(row) {
  try {
    await ElMessageBox.confirm(`确认禁用模板「${row.name}」？禁用后新建合同不会再看到此模板。`, '提示', { type: 'warning' })
  } catch (_) { return }
  await http.delete(`/contract-templates/${row.id}`)
  ElMessage.success('已禁用')
  await loadTemplates()
}

// ── 加载 ──────────────────────────────────────────────────
async function loadParams() {
  params.value = await http.get('/admin/params')
  syncPartyBFromParams()
}
async function loadTemplates() {
  templates.value = await http.get('/contract-templates')
}
onMounted(async () => {
  loading.value = true
  try {
    dicts.value = await http.get('/admin/dict')
    await loadParams()
    await loadTemplates()
    const a = await http.get('/admin/audit', { params: { size: 50 } })
    audits.value = a.list
  } finally { loading.value = false }
})
</script>
