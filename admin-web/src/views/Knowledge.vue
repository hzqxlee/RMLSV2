<template>
  <div v-loading="loading">
    <h2>知识库 <el-tag type="info" size="small">手册 · 案例 · 专家 · SOP</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">厂商手册</div><div class="kpi-value">{{ counts.MANUAL || 0 }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">历史案例</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ counts.CASE || 0 }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">专家经验</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ counts.EXPERT || 0 }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">SOP 规范</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ counts.SOP || 0 }}</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <el-select v-model="docType" placeholder="类型" clearable size="small" @change="load" style="width:140px">
          <el-option value="MANUAL" label="厂商手册" />
          <el-option value="CASE" label="历史案例" />
          <el-option value="EXPERT" label="专家经验" />
          <el-option value="SOP" label="规范 SOP" />
        </el-select>
        <el-input v-model="keyword" placeholder="搜索标题/标签" size="small" style="width:240px" @keyup.enter="load" clearable />
        <el-button size="small" type="primary" @click="load">搜索</el-button>
        <div class="spacer"></div>
        <el-button size="small" type="primary" @click="openForm()">+ 新增文档</el-button>
      </div>
      <el-table :data="list" size="small" @row-click="open" class="el-table--clickable">
        <el-table-column label="类型" width="110">
          <template #default="{row}"><el-tag size="small" :type="typeTag(row.docType)">{{ typeLabel(row.docType) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="260" />
        <el-table-column label="品牌/型号" width="180">
          <template #default="{row}">{{ row.brand || '通用' }} {{ row.model || '' }}</template>
        </el-table-column>
        <el-table-column prop="faultTags" label="故障标签" show-overflow-tooltip />
        <el-table-column label="精选" width="70" align="center">
          <template #default="{row}">
            <span v-if="row.isFeatured === 1" style="color:var(--rms-c-danger); font-size:16px">★</span>
            <span v-else style="color:var(--rms-c-text-placeholder)">☆</span>
          </template>
        </el-table-column>
        <el-table-column label="质量" width="80" align="center">
          <template #default="{row}"><el-tag size="small" :type="row.qualityScore >= 80 ? 'success' : (row.qualityScore >= 60 ? '' : 'warning')">{{ row.qualityScore }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="usageCount" label="使用次数" width="90" align="center" />
      </el-table>
    </el-card>

    <el-dialog v-model="formVisible" :title="form.id ? '编辑文档' : '新增文档'" width="600px">
      <el-form :model="form" label-width="90px" :rules="formRules" ref="formRef">
        <el-form-item label="类型" prop="docType">
          <el-select v-model="form.docType" style="width:100%">
            <el-option value="MANUAL" label="厂商手册" />
            <el-option value="CASE" label="历史案例" />
            <el-option value="EXPERT" label="专家经验" />
            <el-option value="SOP" label="规范 SOP" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" placeholder="文档标题" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="品牌"><el-input v-model="form.brand" placeholder="如迈瑞" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="型号"><el-input v-model="form.model" placeholder="如BS-800M" /></el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="故障标签"><el-input v-model="form.faultTags" placeholder="逗号分隔，如：开机报错,光源故障" /></el-form-item>
        <el-form-item label="摘要"><el-input v-model="form.summary" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="正文"><el-input v-model="form.content" type="textarea" :rows="6" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="showDetail" size="60%" :title="current?.title">
      <div v-if="current">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="类型">{{ typeLabel(current.docType) }}</el-descriptions-item>
          <el-descriptions-item label="品牌型号">{{ current.brand }} {{ current.model }}</el-descriptions-item>
          <el-descriptions-item label="故障标签">{{ current.faultTags }}</el-descriptions-item>
          <el-descriptions-item label="质量分">{{ current.qualityScore }}</el-descriptions-item>
        </el-descriptions>
        <h4>摘要</h4>
        <div style="background:var(--rms-c-bg); padding:12px; border-radius:4px">{{ current.summary }}</div>
        <h4>正文</h4>
        <div style="white-space:pre-wrap; padding:12px; background:var(--rms-c-bg-card); border:1px solid var(--rms-c-border); border-radius:4px">{{ current.content || '（无正文）' }}</div>
        <div style="margin-top:16px; display:flex; gap:8px">
          <el-button size="small" type="primary" @click="openForm(current)">编辑</el-button>
          <el-button size="small" type="danger" @click="deleteDoc(current)">删除</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api/http'
const list = ref([]); const loading = ref(false); const docType = ref(''); const keyword = ref('')
const showDetail = ref(false); const current = ref(null)

// ── Create / Edit form ──
const formVisible = ref(false); const formRef = ref(null); const submitting = ref(false)
const form = ref({ id: null, docType: 'MANUAL', title: '', brand: '', model: '', faultTags: '', summary: '', content: '' })
const formRules = {
  docType: [{ required: true, message: '请选择类型', trigger: 'change' }],
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
}
function openForm(row) {
  if (row) {
    form.value = { id: row.id, docType: row.docType, title: row.title, brand: row.brand || '', model: row.model || '', faultTags: row.faultTags || '', summary: row.summary || '', content: row.content || '' }
  } else {
    form.value = { id: null, docType: 'MANUAL', title: '', brand: '', model: '', faultTags: '', summary: '', content: '' }
  }
  formVisible.value = true
}
async function submitForm() {
  await formRef.value.validate()
  submitting.value = true
  try {
    if (form.value.id) {
      await http.put(`/knowledge/docs/${form.value.id}`, form.value)
      ElMessage.success('保存成功')
    } else {
      await http.post('/knowledge/docs', form.value)
      ElMessage.success('创建成功')
    }
    formVisible.value = false; showDetail.value = false
    await load()
  } finally { submitting.value = false }
}
async function deleteDoc(row) {
  await ElMessageBox.confirm('确定删除该文档？', '确认', { type: 'warning' })
  await http.delete(`/knowledge/docs/${row.id}`)
  ElMessage.success('已删除'); showDetail.value = false; await load()
}
const typeLabel = t => ({ MANUAL: '厂商手册', CASE: '历史案例', EXPERT: '专家经验', SOP: 'SOP' }[t] || t)
const typeTag = t => ({ MANUAL: '', CASE: 'warning', EXPERT: 'danger', SOP: 'success' }[t] || '')
const counts = computed(() => {
  const c = { MANUAL: 0, CASE: 0, EXPERT: 0, SOP: 0 }
  list.value.forEach(d => { c[d.docType] = (c[d.docType] || 0) + 1 })
  return c
})
const load = async () => {
  loading.value = true
  try {
    const d = await http.get('/knowledge/docs', { params: { docType: docType.value, keyword: keyword.value, size: 50 } })
    list.value = d.list
  } finally { loading.value = false }
}
const open = async (row) => {
  current.value = await http.get(`/knowledge/docs/${row.id}`); showDetail.value = true
}
onMounted(load)
</script>
