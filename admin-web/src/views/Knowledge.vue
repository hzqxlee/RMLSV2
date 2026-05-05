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
        <el-button size="small">+ 新增文档</el-button>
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
      </div>
    </el-drawer>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import http from '../api/http'
const list = ref([]); const loading = ref(false); const docType = ref(''); const keyword = ref('')
const showDetail = ref(false); const current = ref(null)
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
