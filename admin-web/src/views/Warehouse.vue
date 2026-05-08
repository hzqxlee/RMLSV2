<template>
  <div v-loading="loading">
    <h2>仓库库存 <el-tag type="info" size="small">配件 + 耗材 + 流水</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">配件 SKU</div><div class="kpi-value">{{ stats.partsSku || 0 }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">库存总值</div><div class="kpi-value">¥ {{ Number(stats.totalValue || 0).toLocaleString() }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">低于安全库存</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ lowCount }}</div><div class="kpi-sub">需补货</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">出入库流水</div><div class="kpi-value">{{ flowsTotal }}</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <el-button @click="openPartForm()"><el-icon><Plus /></el-icon>新增配件</el-button>
        <div class="spacer"></div>
        <el-button type="success" @click="openIn()"><el-icon><Plus /></el-icon>手动入库</el-button>
        <el-button type="primary" @click="openOut()"><el-icon><Minus /></el-icon>手动出库</el-button>
      </div>
      <el-tabs v-model="tab">
        <el-tab-pane label="配件库存" name="parts">
          <el-table :data="parts" size="small" class="el-table--clickable">
            <el-table-column prop="parts.sku" label="SKU" width="140" />
            <el-table-column label="名称" min-width="220">
              <template #default="{row}">
                <div style="font-weight:500">{{ row.parts.name }}</div>
                <div style="font-size:12px; color:var(--rms-c-text-weak)">{{ row.parts.brand }} · {{ row.parts.category }}</div>
              </template>
            </el-table-column>
            <el-table-column label="库存" width="110" align="center">
              <template #default="{row}">
                <div style="display:flex; align-items:center; gap:6px">
                  <el-progress :percentage="Math.min(100, (row.qty / Math.max(1, row.parts.safetyStock * 2)) * 100)" :show-text="false" :color="row.belowSafety ? 'var(--rms-c-danger)' : (row.qty < row.parts.safetyStock * 1.5 ? 'var(--rms-c-warning)' : 'var(--rms-c-success)')" style="flex:1" />
                  <span style="font-size:12px; width:30px">{{ row.qty }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="parts.safetyStock" label="安全库存" width="90" align="center" />
            <el-table-column label="均价" width="110" align="right">
              <template #default="{row}">¥ {{ Number(row.avgCost).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="库存值" width="120" align="right">
              <template #default="{row}">¥ {{ (row.qty * row.avgCost).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="200" align="center">
              <template #default="{row}">
                <el-button size="small" type="success" link @click.stop="openIn(row)">入库</el-button>
                <el-button size="small" type="primary" link @click.stop="openOut(row)" :disabled="Number(row.qty) <= 0">出库</el-button>
                <el-button size="small" link @click.stop="openPartForm(row.parts)">编辑</el-button>
                <el-button size="small" type="danger" link @click.stop="deletePart(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="出入库流水" name="flow">
          <el-table :data="flows" size="small">
            <el-table-column prop="createdAt" label="时间" width="170" />
            <el-table-column label="类型" width="80">
              <template #default="{row}">
                <el-tag size="small" :type="row.flowType === 'IN' ? 'success' : (row.flowType === 'OUT' ? 'primary' : 'warning')">
                  {{ row.flowType === 'IN' ? '入库' : (row.flowType === 'OUT' ? '出库' : '调整') }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="配件" min-width="200">
              <template #default="{row}">
                <div>{{ partsName(row.itemId) }}</div>
                <div style="font-size:12px; color:var(--rms-c-text-weak)">#{{ row.itemId }}</div>
              </template>
            </el-table-column>
            <el-table-column prop="qty" label="数量" width="80" align="right" />
            <el-table-column prop="unitPrice" label="单价" width="110" align="right">
              <template #default="{row}">¥ {{ Number(row.unitPrice || 0).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column prop="totalAmount" label="金额" width="110" align="right">
              <template #default="{row}">¥ {{ Number(row.totalAmount || 0).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column prop="refType" label="来源" width="100">
              <template #default="{row}"><el-tag size="small" type="info">{{ refLabel(row.refType) }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="costOwner" label="归属" width="110">
              <template #default="{row}">
                <el-tag size="small" v-if="row.costOwner === 'CONTRACT'" type="success">合同承担</el-tag>
                <el-tag size="small" v-else-if="row.costOwner === 'CUSTOMER'" type="warning">客户自付</el-tag>
                <span v-else style="color:var(--rms-c-text-placeholder)">—</span>
              </template>
            </el-table-column>
            <el-table-column prop="operatorName" label="操作人" width="100" />
            <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="inVisible" title="手动入库" width="520px">
      <el-form :model="inForm" label-width="90px" :rules="inRules" ref="inFormRef">
        <el-form-item label="配件" prop="partsId">
          <el-select v-model="inForm.partsId" filterable placeholder="选择配件" style="width:100%">
            <el-option v-for="p in parts" :key="p.parts.id" :value="p.parts.id" :label="`${p.parts.sku} · ${p.parts.name}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="数量" prop="qty">
          <el-input-number v-model="inForm.qty" :min="0.01" :precision="2" :step="1" style="width:100%" />
        </el-form-item>
        <el-form-item label="单价" prop="unitPrice">
          <el-input-number v-model="inForm.unitPrice" :min="0" :precision="2" :step="1" style="width:100%" />
        </el-form-item>
        <el-form-item label="来源">
          <el-select v-model="inForm.refType" style="width:100%">
            <el-option value="MANUAL" label="手动入库" />
            <el-option value="PURCHASE" label="采购到货" />
            <el-option value="RETURN" label="退料回库" />
            <el-option value="ADJUST" label="盘盈/调整" />
          </el-select>
        </el-form-item>
        <el-form-item label="操作人">
          <el-input v-model="inForm.operatorName" placeholder="默认：系统" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="inForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="inVisible = false">取消</el-button>
        <el-button type="success" :loading="submitting" @click="submitIn">确定入库</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="outVisible" title="手动出库" width="520px">
      <el-form :model="outForm" label-width="90px" :rules="outRules" ref="outFormRef">
        <el-form-item label="配件" prop="partsId">
          <el-select v-model="outForm.partsId" filterable placeholder="选择配件" style="width:100%">
            <el-option v-for="p in parts" :key="p.parts.id" :value="p.parts.id" :label="`${p.parts.sku} · ${p.parts.name}（余 ${p.qty}）`" :disabled="Number(p.qty) <= 0" />
          </el-select>
        </el-form-item>
        <el-form-item label="数量" prop="qty">
          <el-input-number v-model="outForm.qty" :min="0.01" :precision="2" :step="1" style="width:100%" />
          <div v-if="selectedOutStock != null" style="font-size:12px; color:var(--rms-c-text-weak); margin-top:4px">
            当前库存：{{ selectedOutStock }}
          </div>
        </el-form-item>
        <el-form-item label="关联任务" prop="taskId">
          <el-select v-model="outForm.taskId" filterable placeholder="必须关联维修任务" style="width:100%">
            <el-option v-for="t in tasks" :key="t.id" :value="t.id" :label="`${t.taskNo} · ${t.customerName || ''}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="成本归属">
          <el-radio-group v-model="outForm.costOwner">
            <el-radio value="CONTRACT">合同承担</el-radio>
            <el-radio value="CUSTOMER">客户自付</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="操作人">
          <el-input v-model="outForm.operatorName" placeholder="默认：系统" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="outForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="outVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitOut">确定出库</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="partFormVisible" :title="partForm.id ? '编辑配件' : '新增配件'" width="520px">
      <el-form :model="partForm" label-width="90px" :rules="partRules" ref="partFormRef">
        <el-form-item label="名称" prop="name">
          <el-input v-model="partForm.name" placeholder="配件名称" />
        </el-form-item>
        <el-form-item label="SKU">
          <el-input v-model="partForm.sku" placeholder="自定义编码" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="品牌"><el-input v-model="partForm.brand" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select v-model="partForm.category" filterable allow-create style="width:100%">
                <el-option value="核心配件" label="核心配件" />
                <el-option value="易损件" label="易损件" />
                <el-option value="耗材" label="耗材" />
                <el-option value="工具" label="工具" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="规格"><el-input v-model="partForm.spec" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="单位"><el-input v-model="partForm.unit" placeholder="个/根/套" /></el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="安全库存">
          <el-input-number v-model="partForm.safetyStock" :min="0" style="width:100%" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="partForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="partFormVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitPartForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Minus } from '@element-plus/icons-vue'
import http from '../api/http'

const loading = ref(false); const tab = ref('parts')
const stats = ref({}); const parts = ref([]); const flows = ref([]); const flowsTotal = ref(0)
const tasks = ref([])
const lowCount = computed(() => parts.value.filter(p => p.belowSafety).length)

const partsName = id => {
  const p = parts.value.find(x => x.parts.id === id)
  return p ? p.parts.name : '—'
}
const refLabel = t => ({ MANUAL: '手动', PURCHASE: '采购', RETURN: '退料', ADJUST: '调整', TASK: '任务领用' }[t] || t || '—')

async function refresh() {
  loading.value = true
  try {
    stats.value = await http.get('/inventory/stats')
    const p = await http.get('/inventory/parts', { params: { size: 50 } })
    parts.value = p.list
    const f = await http.get('/inventory/flows', { params: { size: 50 } })
    flows.value = f.list; flowsTotal.value = f.total
  } finally { loading.value = false }
}

onMounted(async () => {
  await refresh()
  try {
    const t = await http.get('/tasks', { params: { size: 100 } })
    tasks.value = t.list
  } catch (_) { tasks.value = [] }
})

// ── Inbound ───────────────────────────────────────────────
const inVisible = ref(false); const inFormRef = ref(null); const submitting = ref(false)
const inForm = ref({ partsId: null, qty: 1, unitPrice: 0, refType: 'MANUAL', operatorName: '', remark: '' })
const inRules = {
  partsId: [{ required: true, message: '请选择配件', trigger: 'change' }],
  qty:     [{ required: true, message: '请输入数量', trigger: 'blur' }],
}
function openIn(row) {
  inForm.value = {
    partsId: row ? row.parts.id : null,
    qty: 1,
    unitPrice: row ? Number(row.avgCost || 0) : 0,
    refType: 'MANUAL', operatorName: '', remark: '',
  }
  inVisible.value = true
}
async function submitIn() {
  await inFormRef.value.validate()
  submitting.value = true
  try {
    await http.post('/inventory/in', inForm.value)
    ElMessage.success('入库成功')
    inVisible.value = false
    await refresh()
  } finally { submitting.value = false }
}

// ── Outbound ──────────────────────────────────────────────
const outVisible = ref(false); const outFormRef = ref(null)
const outForm = ref({ partsId: null, qty: 1, taskId: null, costOwner: 'CONTRACT', operatorName: '', remark: '' })
const outRules = {
  partsId: [{ required: true, message: '请选择配件', trigger: 'change' }],
  qty:     [{ required: true, message: '请输入数量', trigger: 'blur' }],
  taskId:  [{ required: true, message: '出库必须关联任务', trigger: 'change' }],
}
const selectedOutStock = computed(() => {
  const p = parts.value.find(x => x.parts.id === outForm.value.partsId)
  return p ? Number(p.qty) : null
})
function openOut(row) {
  outForm.value = {
    partsId: row ? row.parts.id : null,
    qty: 1, taskId: null, costOwner: 'CONTRACT', operatorName: '', remark: '',
  }
  outVisible.value = true
}
async function submitOut() {
  await outFormRef.value.validate()
  if (selectedOutStock.value != null && outForm.value.qty > selectedOutStock.value) {
    ElMessage.error(`库存不足：仅剩 ${selectedOutStock.value}`)
    return
  }
  submitting.value = true
  try {
    await http.post(`/cost/task/${outForm.value.taskId}/parts-usage`, {
      partsId: outForm.value.partsId,
      qty: outForm.value.qty,
      costOwner: outForm.value.costOwner,
      remark: outForm.value.remark,
    })
    ElMessage.success('出库成功')
    outVisible.value = false
    await refresh()
  } finally { submitting.value = false }
}

// ── Parts SKU CRUD ───────────────────────────────────────
const partFormVisible = ref(false); const partFormRef = ref(null)
const partForm = ref({ id: null, name: '', sku: '', brand: '', category: '核心配件', spec: '', unit: '个', safetyStock: 0, remark: '' })
const partRules = { name: [{ required: true, message: '请输入配件名称', trigger: 'blur' }] }
function openPartForm(p) {
  if (p) {
    partForm.value = { id: p.id, name: p.name, sku: p.sku || '', brand: p.brand || '', category: p.category || '核心配件', spec: p.spec || '', unit: p.unit || '个', safetyStock: p.safetyStock || 0, remark: p.remark || '' }
  } else {
    partForm.value = { id: null, name: '', sku: '', brand: '', category: '核心配件', spec: '', unit: '个', safetyStock: 0, remark: '' }
  }
  partFormVisible.value = true
}
async function submitPartForm() {
  await partFormRef.value.validate()
  submitting.value = true
  try {
    if (partForm.value.id) {
      await http.put(`/inventory/parts/${partForm.value.id}`, partForm.value)
      ElMessage.success('保存成功')
    } else {
      await http.post('/inventory/parts', partForm.value)
      ElMessage.success('创建成功')
    }
    partFormVisible.value = false
    await refresh()
  } finally { submitting.value = false }
}
async function deletePart(row) {
  await ElMessageBox.confirm(`确定删除配件「${row.parts.name}」？有流水记录的配件不能删除。`, '确认', { type: 'warning' })
  try {
    await http.delete(`/inventory/parts/${row.parts.id}`)
    ElMessage.success('已删除')
    await refresh()
  } catch (_) { /* error handled by http interceptor */ }
}
</script>
