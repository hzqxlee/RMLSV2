<template>
  <div>
    <h2>🤖 AI 实验台</h2>
    <el-alert type="info" :closable="false" style="margin-bottom:16px">
      直接调用接入的云端大模型（腾讯 LKE AP · hunyuan-2.0-instruct）。所有 prompt 和解析逻辑可在 ai-service 中扩展。
    </el-alert>

    <el-row :gutter="16">
      <el-col :span="12">
        <el-card>
          <template #header><span>📝 报修自然语言解析</span></template>
          <el-input v-model="intakeText" type="textarea" :rows="4" placeholder="例如：HP6890 开机报 Err 23 点火不成功，下午工程师要过来。"></el-input>
          <div style="margin-top:10px">
            <el-button type="primary" :loading="intakeLoading" @click="runIntake">调用 AI 解析</el-button>
            <el-button @click="intakeText = '实验室生产都停了，这台液相泵压力完全上不来，今天必须搞定！'">示例 1（紧急）</el-button>
            <el-button @click="intakeText = '气相色谱 Shimadzu GC-2010 最近基线漂移，下周有空帮忙看看'">示例 2（普通）</el-button>
          </div>
          <div v-if="intakeResult" style="margin-top:14px; padding:12px; background:var(--rms-c-bg); border:1px solid #d3adf7; border-radius:6px">
            <b style="color:#722ed1">解析结果：</b>
            <pre style="margin:8px 0 0; font-size:12px; white-space:pre-wrap">{{ JSON.stringify(intakeResult.data, null, 2) }}</pre>
          </div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card>
          <template #header><span>🔍 故障诊断助手</span></template>
          <el-form label-width="80px">
            <el-form-item label="品牌">
              <el-input v-model="diagForm.brand" placeholder="Agilent" />
            </el-form-item>
            <el-form-item label="型号">
              <el-input v-model="diagForm.model" placeholder="HP6890" />
            </el-form-item>
            <el-form-item label="故障现象">
              <el-input v-model="diagForm.symptom" type="textarea" :rows="3" placeholder="开机报 Err 23，点火不成功，FID 无信号" />
            </el-form-item>
          </el-form>
          <el-button type="primary" :loading="diagLoading" @click="runDiag">调用 AI 诊断</el-button>
          <div v-if="diagResult" style="margin-top:14px">
            <div v-for="(c, i) in diagResult.data.topCauses" :key="i" class="cause-item">
              <el-tag size="small" :type="i === 0 ? 'danger' : (i === 1 ? 'warning' : 'info')">TOP{{ i + 1 }}</el-tag>
              <b style="margin-left:6px">{{ c.cause }}</b>
              <span class="conf">{{ (c.confidence * 100).toFixed(0) }}%</span>
              <div class="steps">{{ c.checkSteps }}</div>
            </div>
            <div style="color:var(--rms-c-text-weak); font-size:12px; margin-top:10px; text-align:right">
              {{ diagResult.data.tokens }} tokens · {{ diagResult.data.latencyMs }}ms
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>
<script setup>
import { ref } from 'vue'
import http from '../api/http'
import { ElMessage } from 'element-plus'

const intakeText = ref('')
const intakeResult = ref(null)
const intakeLoading = ref(false)

const diagForm = ref({ brand: 'Agilent', model: 'HP6890', symptom: '开机报 Err 23，点火不成功' })
const diagResult = ref(null)
const diagLoading = ref(false)

const runIntake = async () => {
  if (!intakeText.value.trim()) return
  intakeLoading.value = true
  try {
    const r = await http.post('/ai/intake/parse', { text: intakeText.value })
    intakeResult.value = r
  } catch (e) { ElMessage.error('AI 调用失败') }
  finally { intakeLoading.value = false }
}

const runDiag = async () => {
  if (!diagForm.value.symptom.trim()) return
  diagLoading.value = true
  try {
    const r = await http.post('/ai/diagnose', diagForm.value)
    diagResult.value = r
  } catch (e) { ElMessage.error('AI 调用失败') }
  finally { diagLoading.value = false }
}
</script>
<style>
.cause-item { padding: 10px 0; border-bottom: 1px dashed var(--rms-c-border); }
.cause-item:last-child { border-bottom: 0; }
.cause-item .conf { color: var(--rms-c-text-weak); font-size: 12px; margin-left: 8px; }
.cause-item .steps { color: var(--rms-c-text-sub); font-size: 12px; margin-top: 6px; line-height: 1.6; }
</style>
