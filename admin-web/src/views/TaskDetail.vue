<template>
  <div v-loading="loading">
    <div style="display:flex; align-items:center; gap:12px; margin-bottom:10px">
      <el-button @click="$router.back()">← 返回</el-button>
      <h2 style="margin:0" v-if="task">{{ task.taskNo }} · {{ typeLabel(task.taskType) }}</h2>
    </div>
    <div v-if="task">
      <el-row :gutter="16">
        <el-col :span="16">
          <el-card>
            <el-descriptions :column="3" border>
              <el-descriptions-item label="状态"><el-tag>{{ statusLabel(task.status) }}</el-tag></el-descriptions-item>
              <el-descriptions-item label="紧急度">
                <el-tag size="small" :type="task.priority==='URGENT'?'danger':'info'">{{ task.priority }}</el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="合同内免费">
                <el-tag size="small" :type="task.isFree===1?'success':'info'">{{ task.isFree === 1 ? '是' : '否' }}</el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="客户">{{ task.customerName }}</el-descriptions-item>
              <el-descriptions-item label="仪器">{{ task.instrumentLabel || '—' }}</el-descriptions-item>
              <el-descriptions-item label="合同号">{{ task.contractNo || '—' }}</el-descriptions-item>
              <el-descriptions-item label="主修">{{ task.primaryEngineerName || '未派' }}</el-descriptions-item>
              <el-descriptions-item label="来源">{{ sourceLabel(task.source) }}</el-descriptions-item>
              <el-descriptions-item label="创建时间">{{ fmt(task.createdAt) }}</el-descriptions-item>
              <el-descriptions-item label="故障描述" :span="3">{{ task.faultDesc }}</el-descriptions-item>
            </el-descriptions>

            <el-divider />
            <div>
              <b>操作 </b>
              <el-button v-if="canEdit" size="small" @click="openEdit"><el-icon><Edit /></el-icon>编辑</el-button>
              <el-button v-if="task.status==='NEW'" type="primary" size="small" @click="dispatchDlg = true">派工</el-button>
              <el-button v-for="ns in nextStatuses(task.status)" :key="ns" size="small" @click="doTransition(ns)">推进到 {{ statusLabel(ns) }}</el-button>
              <el-button v-if="!['CLOSED','CANCELLED'].includes(task.status)" size="small" type="danger" @click="doCancel">取消任务</el-button>
              <el-button v-if="['DONE','VERIFIED','CLOSED'].includes(task.status)" size="small" type="success" @click="genReport" :loading="reportLoading"><el-icon><Document /></el-icon>AI 生成服务报告</el-button>
              <el-button v-if="task.status==='DISPATCHED'" size="small" type="warning" @click="doCheckin('DEPART')"><el-icon><Position /></el-icon>出发</el-button>
              <el-button v-if="task.status==='EN_ROUTE'" size="small" type="warning" @click="doCheckin('ARRIVE')"><el-icon><LocationInformation /></el-icon>到达</el-button>
              <el-button v-if="['ONSITE','DIAGNOSED','REPAIRING'].includes(task.status)" size="small" @click="doCheckin('START_WORK')"><el-icon><VideoPlay /></el-icon>开工</el-button>
              <el-button v-if="['ONSITE','DIAGNOSED','REPAIRING'].includes(task.status)" size="small" @click="doCheckin('LEAVE')"><el-icon><VideoPause /></el-icon>离开</el-button>
            </div>
          </el-card>

          <!-- 成本卡 -->
          <el-card style="margin-top:16px" v-if="cost">
            <template #header><span><el-icon><Money /></el-icon> 成本明细</span></template>
            <el-descriptions :column="4" border>
              <el-descriptions-item label="工时成本">¥ {{ fmtMoney(cost.summary?.laborCost) }}</el-descriptions-item>
              <el-descriptions-item label="配件承担">¥ {{ fmtMoney(cost.summary?.partsCostBear) }}</el-descriptions-item>
              <el-descriptions-item label="差旅">¥ {{ fmtMoney(travelCost) }}</el-descriptions-item>
              <el-descriptions-item label="邮寄费">¥ {{ fmtMoney(postageCost) }}</el-descriptions-item>
              <el-descriptions-item label="其他费用">¥ {{ fmtMoney(otherCost) }}</el-descriptions-item>
              <el-descriptions-item label="总成本"><b style="color:var(--rms-c-danger)">¥ {{ fmtMoney(cost.summary?.totalCost) }}</b></el-descriptions-item>
              <el-descriptions-item label="工时">{{ cost.summary?.totalHours || 0 }} h</el-descriptions-item>
              <el-descriptions-item label="参与工程师">{{ cost.summary?.engineerCount || 0 }} 人</el-descriptions-item>
              <el-descriptions-item label="可计费">¥ {{ fmtMoney(cost.summary?.revenue) }}</el-descriptions-item>
              <el-descriptions-item label="毛利"><span :style="{color: (cost.summary?.grossProfit || 0) < 0 ? 'var(--rms-c-danger)' : 'var(--rms-c-success)'}">¥ {{ fmtMoney(cost.summary?.grossProfit) }}</span></el-descriptions-item>
            </el-descriptions>
            <el-tabs style="margin-top:12px">
              <el-tab-pane label="工时事件">
                <el-table :data="cost.timesheet" size="small">
                  <el-table-column label="事件" width="120">
                    <template #default="{row}"><el-tag size="small">{{ eventLabel(row.eventType) }}</el-tag></template>
                  </el-table-column>
                  <el-table-column prop="eventTime" label="时间" width="180" />
                  <el-table-column prop="source" label="来源" width="80" />
                  <el-table-column prop="note" label="备注" />
                </el-table>
              </el-tab-pane>
              <el-tab-pane label="费用明细">
                <div style="margin-bottom:8px; text-align:right">
                  <el-button size="small" type="primary" plain @click="addExpenseDlg = true"><el-icon><Plus /></el-icon>添加费用</el-button>
                </div>
                <el-table :data="cost.expenses" size="small">
                  <el-table-column label="分类" width="90">
                    <template #default="{row}">
                      <el-tag size="small" :type="expenseGroupTagType(row.expenseType)">{{ expenseGroupLabel(row.expenseType) }}</el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column label="类型" width="100">
                    <template #default="{row}">{{ expenseTypeLabel(row.expenseType) }}</template>
                  </el-table-column>
                  <el-table-column prop="amount" label="金额" width="110" align="right">
                    <template #default="{row}">¥ {{ Number(row.amount || 0).toFixed(2) }}</template>
                  </el-table-column>
                  <el-table-column prop="engineerName" label="工程师" width="100" />
                  <el-table-column label="审批" width="90">
                    <template #default="{row}">
                      <el-tag size="small" :type="row.approvalStatus === 'APPROVED' ? 'success' : 'warning'">
                        {{ row.approvalStatus === 'APPROVED' ? '已批' : '待批' }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column prop="remark" label="备注" show-overflow-tooltip />
                </el-table>
              </el-tab-pane>
              <el-tab-pane label="配件使用">
                <div style="margin-bottom:8px; text-align:right">
                  <el-button size="small" type="primary" plain @click="openPartsDlg"><el-icon><Plus /></el-icon>领用配件</el-button>
                </div>
                <el-table :data="cost.partsUsage" size="small">
                  <el-table-column prop="partsName" label="配件" min-width="160" />
                  <el-table-column prop="qty" label="数量" width="80" align="right" />
                  <el-table-column label="单价" width="100" align="right">
                    <template #default="{row}">¥ {{ Number(row.unitCost || 0).toFixed(2) }}</template>
                  </el-table-column>
                  <el-table-column label="成本" width="110" align="right">
                    <template #default="{row}">¥ {{ Number(row.totalCost || 0).toFixed(2) }}</template>
                  </el-table-column>
                  <el-table-column label="归属" width="100">
                    <template #default="{row}">
                      <el-tag size="small" :type="row.costOwner === 'CONTRACT' ? 'success' : 'warning'">
                        {{ row.costOwner === 'CONTRACT' ? '合同承担' : '客户自付' }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column prop="remark" label="备注" show-overflow-tooltip />
                </el-table>
              </el-tab-pane>
            </el-tabs>
          </el-card>

          <!-- 服务报告 -->
          <el-card v-if="reports.length" style="margin-top:16px">
            <template #header><span><el-icon><Document /></el-icon> 服务报告</span></template>
            <el-collapse>
              <el-collapse-item v-for="r in reports" :key="r.id" :title="`v${r.version} · ${r.title} · ${fmt(r.generatedAt)}`" :name="r.id">
                <pre style="white-space:pre-wrap; background: var(--rms-c-bg); padding:12px; border-radius:4px">{{ r.contentMd }}</pre>
                <div style="display:flex; align-items:center; justify-content:space-between; gap:12px">
                  <div style="color:var(--rms-c-text-weak); font-size:12px">
                    {{ r.tokens }} tokens · {{ r.latencyMs }}ms
                    <span v-if="r.editedAt"> · 已编辑 {{ fmt(r.editedAt) }}</span>
                    <span v-if="r.sentAt"> · 已发送 {{ fmt(r.sentAt) }}</span>
                  </div>
                  <div style="display:flex; gap:8px; align-items:center">
                    <el-button size="small" @click="openReportEdit(r)"><el-icon><Edit /></el-icon>编辑</el-button>
                    <el-button size="small" @click="downloadReportDocx(r)"><el-icon><Document /></el-icon>下载Word</el-button>
                    <el-button v-if="canMarkReportSent" size="small" type="success" :disabled="!!r.sentAt" @click="markReportSent(r)">标记已发送</el-button>
                  </div>
                </div>
              </el-collapse-item>
            </el-collapse>
          </el-card>

          <!-- 工作日志 -->
          <el-card style="margin-top:16px">
            <template #header>
              <span><el-icon><Memo /></el-icon> 工作日志</span>
              <el-button size="small" type="primary" link style="float:right" @click="addWorklogDlg = true"><el-icon><Plus /></el-icon>添加</el-button>
            </template>
            <div v-if="worklogs.length === 0" style="text-align:center;padding:20px;color:var(--rms-c-text-weak)">暂无日志</div>
            <el-timeline v-else>
              <el-timeline-item v-for="w in worklogs" :key="w.id" :timestamp="fmt(w.createdAt)" placement="top">
                <el-tag size="small" :type="worklogTypeTag(w.logType)">{{ worklogTypeLabel(w.logType) }}</el-tag>
                <span v-if="w.content" style="margin-left:8px">{{ w.content }}</span>
                <div v-if="w.fileUrl" style="margin-top:4px">
                  <el-image v-if="w.fileUrl.match(/\.(jpg|png|jpeg|webp)$/i)" :src="w.fileUrl" style="width:120px;height:80px;border-radius:4px" fit="cover" :preview-src-list="[w.fileUrl]" />
                </div>
              </el-timeline-item>
            </el-timeline>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header><span><el-icon><Cpu /></el-icon> AI 诊断助手</span></template>
            <el-button v-if="task.instrumentId" type="primary" style="width:100%" :loading="aiLoading" @click="runDiagnose">让 AI 分析可能原因</el-button>
            <el-empty v-else description="未绑定仪器" :image-size="60" />
            <div v-if="diagnosis" style="margin-top:12px">
              <div v-for="(c, i) in diagnosis.topCauses" :key="i" class="cause-item">
                <div>
                  <el-tag size="small" :type="i===0?'danger':(i===1?'warning':'info')">TOP{{ i+1 }}</el-tag>
                  <b style="margin-left:6px">{{ c.cause }}</b>
                  <span class="conf">{{ (c.confidence * 100).toFixed(0) }}%</span>
                </div>
                <div class="steps">{{ c.checkSteps }}</div>
              </div>
              <div v-if="diagnosis.suggestedParts?.length" style="margin-top:10px">
                <b>建议配件</b>：<el-tag v-for="p in diagnosis.suggestedParts" :key="p.name" size="small" style="margin-right:4px">{{ p.name }}</el-tag>
              </div>
              <div style="color:var(--rms-c-text-weak); font-size:12px; margin-top:10px">预计工时 {{ diagnosis.estimatedHours }}h · {{ diagnosis.tokens }} tokens · {{ diagnosis.latencyMs }}ms</div>
            </div>
          </el-card>

          <!-- 相关知识库 -->
          <el-card style="margin-top:16px">
            <template #header><span><el-icon><Search /></el-icon> 相关知识库</span></template>
            <div v-if="knowledgeHits.length">
              <div v-for="k in knowledgeHits" :key="k.id" class="knowledge-hit">
                <div class="knowledge-title">
                  <el-tag size="small" :type="knowledgeTypeTag(k.docType)">{{ knowledgeTypeLabel(k.docType) }}</el-tag>
                  <b>{{ k.title }}</b>
                  <span class="knowledge-score">{{ k.score }}</span>
                </div>
                <div class="knowledge-meta">{{ k.brand || '通用' }} {{ k.model || '' }} · {{ k.reason }}</div>
                <div v-if="k.summary" class="knowledge-summary">{{ k.summary }}</div>
              </div>
            </div>
            <el-empty v-else description="暂无匹配资料" :image-size="40" />
          </el-card>

          <!-- 诊断记录 -->
          <el-card style="margin-top:16px">
            <template #header><span><el-icon><Search /></el-icon> 诊断记录</span></template>
            <div v-if="diagnosisRecord">
              <el-descriptions :column="1" size="small" border>
                <el-descriptions-item label="症状">{{ diagnosisRecord.symptom || '—' }}</el-descriptions-item>
                <el-descriptions-item label="最终原因">{{ diagnosisRecord.finalCause || '—' }}</el-descriptions-item>
                <el-descriptions-item label="解决方案">{{ diagnosisRecord.solution || '—' }}</el-descriptions-item>
                <el-descriptions-item label="复发风险">{{ diagnosisRecord.recurrenceRisk || '—' }}</el-descriptions-item>
              </el-descriptions>
            </div>
            <el-empty v-else description="暂无诊断记录" :image-size="40" />
          </el-card>

          <!-- 报价 -->
          <el-card style="margin-top:16px" v-if="quotation">
            <template #header><span><el-icon><Tickets /></el-icon> 报价单 {{ quotation.quoteNo }}</span></template>
            <el-descriptions :column="1" size="small" border>
              <el-descriptions-item label="人工费">¥{{ fmtMoney(quotation.laborAmount) }}</el-descriptions-item>
              <el-descriptions-item label="配件费">¥{{ fmtMoney(quotation.partsAmount) }}</el-descriptions-item>
              <el-descriptions-item label="其他费">¥{{ fmtMoney(quotation.expenseAmount) }}</el-descriptions-item>
              <el-descriptions-item label="总计"><b style="color:var(--rms-c-danger)">¥{{ fmtMoney(quotation.totalAmount) }}</b></el-descriptions-item>
              <el-descriptions-item label="状态">
                <el-tag size="small" :type="quotationStatusType(quotation.status)">{{ quotationStatusLabel(quotation.status) }}</el-tag>
              </el-descriptions-item>
            </el-descriptions>
          </el-card>

          <!-- 验收 -->
          <el-card style="margin-top:16px" v-if="acceptance">
            <template #header><span><el-icon><Check /></el-icon> 验收信息</span></template>
            <el-descriptions :column="1" size="small" border>
              <el-descriptions-item label="签字人">{{ acceptance.customerSignerName || '—' }}</el-descriptions-item>
              <el-descriptions-item label="电话">{{ acceptance.customerSignerPhone || '—' }}</el-descriptions-item>
              <el-descriptions-item label="评分">
                <el-rate v-model="acceptance.rating" disabled show-score />
              </el-descriptions-item>
              <el-descriptions-item label="评价">{{ acceptance.comment || '—' }}</el-descriptions-item>
            </el-descriptions>
          </el-card>
        </el-col>
      </el-row>
    </div>

    <!-- 添加工作日志弹窗 -->
    <el-dialog v-model="addWorklogDlg" title="添加工作日志" width="500px">
      <el-form label-width="60px">
        <el-form-item label="类型">
          <el-select v-model="worklogForm.logType" style="width:100%">
            <el-option value="TEXT" label="文字" />
            <el-option value="PHOTO" label="照片" />
            <el-option value="CHECKIN" label="签到" />
          </el-select>
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="worklogForm.content" type="textarea" :rows="3" placeholder="填写工作内容..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addWorklogDlg = false">取消</el-button>
        <el-button type="primary" @click="submitWorklog">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="partsDlg" title="领用配件" width="520px">
      <el-form :model="partsForm" :rules="partsRules" ref="partsFormRef" label-width="90px">
        <el-form-item label="配件" prop="partsId">
          <el-select v-model="partsForm.partsId" filterable placeholder="从库存里选配件" style="width:100%">
            <el-option v-for="p in partsList" :key="p.parts.id" :value="p.parts.id"
              :label="`${p.parts.sku} · ${p.parts.name} · 余 ${p.qty}`" :disabled="Number(p.qty) <= 0" />
          </el-select>
          <div v-if="selectedPartsStock != null" style="font-size:12px; color:var(--rms-c-text-weak); margin-top:4px">
            当前库存 {{ selectedPartsStock }} · 均价 ¥ {{ Number(selectedPartsAvgCost).toFixed(2) }}
          </div>
        </el-form-item>
        <el-form-item label="使用数量" prop="qty">
          <el-input-number v-model="partsForm.qty" :min="0.01" :precision="2" :step="1" style="width:100%" />
        </el-form-item>
        <el-form-item label="成本归属">
          <el-radio-group v-model="partsForm.costOwner">
            <el-radio value="CONTRACT">合同承担（免费维修）</el-radio>
            <el-radio value="CUSTOMER">客户自付</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="partsForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="partsDlg = false">取消</el-button>
        <el-button type="primary" :loading="partsSaving" @click="submitParts">确定领用</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="reportEditDlg" title="编辑服务报告" width="760px">
      <el-form label-width="70px">
        <el-form-item label="标题">
          <el-input v-model="reportEditForm.title" />
        </el-form-item>
        <el-form-item label="正文">
          <el-input v-model="reportEditForm.contentMd" type="textarea" :rows="18" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportEditDlg = false">取消</el-button>
        <el-button type="primary" :loading="reportEditSaving" @click="saveReportEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editDlg" title="编辑报修" width="560px">
      <el-form :model="editForm" label-width="90px">
        <el-form-item label="故障描述">
          <el-input v-model="editForm.faultDesc" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="紧急度">
          <el-radio-group v-model="editForm.priority">
            <el-radio value="NORMAL">普通</el-radio>
            <el-radio value="URGENT">紧急</el-radio>
            <el-radio value="CRITICAL">重大</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="计费方式">
          <el-radio-group v-model="editForm.isFree">
            <el-radio :value="1">合同内免费</el-radio>
            <el-radio :value="0">客户自费</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="预计到场">
          <el-date-picker v-model="editForm.expectedArriveAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width:100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="editForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editDlg = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="dispatchDlg" title="派工" width="400px">
      <el-select v-model="pickEngineer" style="width:100%" placeholder="选择工程师">
        <el-option v-for="e in engineers" :key="e.id" :value="e.id" :label="`${e.realName}${e.isOutsourced===1?' (外协)':''} · ${e.level || ''}`" />
      </el-select>
      <template #footer>
        <el-button @click="dispatchDlg = false">取消</el-button>
        <el-button type="primary" @click="doDispatch">确认</el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="addExpenseDlg" title="添加费用" width="440px">
      <el-form label-width="80px">
        <el-form-item label="类型">
          <el-select v-model="expense.expenseType" style="width:100%">
            <el-option-group label="差旅">
              <el-option value="TOLL" label="高速费" />
              <el-option value="FUEL" label="油费" />
              <el-option value="PARKING" label="停车费" />
              <el-option value="MEAL" label="餐饮" />
              <el-option value="LODGING" label="住宿" />
            </el-option-group>
            <el-option-group label="邮寄">
              <el-option value="POSTAGE" label="邮寄费" />
            </el-option-group>
            <el-option-group label="其他">
              <el-option value="OTHER" label="其他费用" />
            </el-option-group>
          </el-select>
        </el-form-item>
        <el-form-item label="金额"><el-input-number v-model="expense.amount" :min="0" :precision="2" :step="10" :controls="false" style="width:100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="expense.remark" placeholder="选填，如配件邮寄、客户报销说明" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addExpenseDlg = false">取消</el-button>
        <el-button type="primary" @click="doAddExpense">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Check, Cpu, Document, Edit, LocationInformation, Memo, Money, Plus, Position, Search, Tickets, VideoPlay, VideoPause } from '@element-plus/icons-vue'
import http, { httpGetBlob } from '../api/http'
import { useAuthStore } from '../stores/auth'
import { taskTypeLabel, taskStatusLabel } from '../constants/status'

const route = useRoute()
const auth = useAuthStore()
const task = ref(null); const cost = ref(null); const reports = ref([]); const engineers = ref([])
const knowledgeHits = ref([])
const loading = ref(false); const dispatchDlg = ref(false); const pickEngineer = ref(null)
const diagnosis = ref(null); const aiLoading = ref(false); const reportLoading = ref(false)
const addExpenseDlg = ref(false); const expense = reactive({ expenseType: 'TOLL', amount: '0', remark: '' })
const worklogs = ref([]); const addWorklogDlg = ref(false); const worklogForm = reactive({ logType: 'TEXT', content: '' })
const diagnosisRecord = ref(null); const quotation = ref(null); const acceptance = ref(null)
const reportEditDlg = ref(false); const reportEditSaving = ref(false); const reportEditing = ref(null)
const reportEditForm = reactive({ title: '', contentMd: '' })
const editDlg = ref(false); const editSaving = ref(false)
const editForm = reactive({ faultDesc: '', priority: 'NORMAL', isFree: 0, contractId: null, expectedArriveAt: '', remark: '' })
const partsDlg = ref(false); const partsSaving = ref(false); const partsList = ref([])
const partsForm = reactive({ partsId: null, qty: 1, costOwner: 'CONTRACT', remark: '' })
const partsFormRef = ref(null)
const partsRules = {
  partsId: [{ required: true, message: '请选择配件', trigger: 'change' }],
  qty:     [{ required: true, message: '请输入数量', trigger: 'blur' }],
}
const selectedPartsStock = computed(() => {
  const p = partsList.value.find(x => x.parts.id === partsForm.partsId)
  return p ? Number(p.qty) : null
})
const selectedPartsAvgCost = computed(() => {
  const p = partsList.value.find(x => x.parts.id === partsForm.partsId)
  return p ? Number(p.avgCost || 0) : 0
})
const expenseTypeLabel = t => ({ TOLL: '高速费', FUEL: '油费', PARKING: '停车费', MEAL: '餐饮', LODGING: '住宿', POSTAGE: '邮寄费', OTHER: '其他费用' }[t] || t)
const expenseGroupLabel = t => {
  if (['TOLL', 'FUEL', 'PARKING', 'MEAL', 'LODGING'].includes(t)) return '差旅'
  if (t === 'POSTAGE') return '邮寄费'
  return '其他费用'
}
const expenseGroupTagType = t => {
  if (['TOLL', 'FUEL', 'PARKING', 'MEAL', 'LODGING'].includes(t)) return 'success'
  if (t === 'POSTAGE') return 'warning'
  return 'info'
}

const fmtMoney = v => Number(v || 0).toFixed(2)
const worklogTypeLabel = t => ({ TEXT: '文字', PHOTO: '照片', VIDEO: '视频', CHECKIN: '签到' }[t] || t)
const worklogTypeTag = t => ({ TEXT: 'info', PHOTO: 'success', VIDEO: 'warning', CHECKIN: 'primary' }[t] || '')
const quotationStatusLabel = s => ({ DRAFT: '草稿', SENT: '已发送', CUSTOMER_APPROVED: '客户已确认', REJECTED: '已驳回' }[s] || s)
const quotationStatusType = s => ({ DRAFT: 'info', SENT: 'warning', CUSTOMER_APPROVED: 'success', REJECTED: 'danger' }[s] || '')
const submitWorklog = async () => {
  if (!worklogForm.content && worklogForm.logType === 'TEXT') { ElMessage.warning('请输入内容'); return }
  await http.post(`/tasks/${task.value.id}/worklogs`, { logType: worklogForm.logType, content: worklogForm.content })
  ElMessage.success('已添加'); addWorklogDlg.value = false; worklogForm.content = ''; load()
}
const sumExpenseByTypes = (types) => {
  const list = (cost.value?.expenses || []).filter(e => e.approvalStatus === 'APPROVED' && types.includes(e.expenseType))
  return list.reduce((s, e) => s + Number(e.amount || 0), 0)
}
const travelCost = computed(() => sumExpenseByTypes(['TOLL', 'FUEL', 'PARKING', 'MEAL', 'LODGING']))
const postageCost = computed(() => sumExpenseByTypes(['POSTAGE']))
const otherCost = computed(() => sumExpenseByTypes(['OTHER']))

async function openPartsDlg() {
  partsForm.partsId = null; partsForm.qty = 1; partsForm.costOwner = (task.value?.isFree === 1 ? 'CONTRACT' : 'CUSTOMER'); partsForm.remark = ''
  try {
    const d = await http.get('/inventory/parts', { params: { size: 200 } })
    partsList.value = d.list
  } catch (_) { partsList.value = [] }
  partsDlg.value = true
}
async function submitParts() {
  await partsFormRef.value.validate()
  if (selectedPartsStock.value != null && partsForm.qty > selectedPartsStock.value) {
    ElMessage.error(`库存不足，仅剩 ${selectedPartsStock.value}`); return
  }
  partsSaving.value = true
  try {
    await http.post(`/cost/task/${task.value.id}/parts-usage`, {
      partsId: partsForm.partsId, qty: partsForm.qty, costOwner: partsForm.costOwner, remark: partsForm.remark,
    })
    ElMessage.success('已领用')
    partsDlg.value = false
    await load()
  } finally { partsSaving.value = false }
}

const hasRole = r => (auth.user?.roles || []).includes(r)
const canMarkReportSent = computed(() => hasRole('BOSS') || hasRole('STAFF'))
const canEdit = computed(() => {
  if (!task.value) return false
  if (!['NEW', 'DISPATCHED'].includes(task.value.status)) return false
  if (hasRole('BOSS') || hasRole('STAFF')) return true
  // 工程师：只能改自己创建的
  return hasRole('ENGINEER') && auth.user?.id === task.value.createdBy
})

function openEdit() {
  editForm.faultDesc = task.value.faultDesc || ''
  editForm.priority = task.value.priority || 'NORMAL'
  editForm.isFree = task.value.isFree ?? 0
  editForm.contractId = task.value.contractId
  editForm.expectedArriveAt = task.value.expectedArriveAt || ''
  editForm.remark = task.value.remark || ''
  editDlg.value = true
}
async function submitEdit() {
  editSaving.value = true
  try {
    await http.put(`/tasks/${task.value.id}`, {
      faultDesc: editForm.faultDesc,
      priority: editForm.priority,
      isFree: editForm.isFree,
      contractId: editForm.contractId,
      expectedArriveAt: editForm.expectedArriveAt || null,
      remark: editForm.remark,
    })
    ElMessage.success('已保存')
    editDlg.value = false
    await load()
  } finally { editSaving.value = false }
}

const typeLabel = taskTypeLabel
const statusLabel = taskStatusLabel
const knowledgeTypeLabel = t => ({ MANUAL: '手册', CASE: '案例', EXPERT: '经验', SOP: 'SOP' }[t] || t)
const knowledgeTypeTag = t => ({ MANUAL: '', CASE: 'warning', EXPERT: 'danger', SOP: 'success' }[t] || '')
const sourceLabel = s => ({ CUSTOMER: '客户来电', QR: '扫码自助', PLAN: '计划自动', STAFF: '后勤录入', PROACTIVE: '工程师发现' }[s] || s)
const fmt = iso => iso ? new Date(iso).toLocaleString('zh-CN') : ''
const NEXT_MAP = {
  DISPATCHED: ['EN_ROUTE', 'ONSITE'],
  EN_ROUTE: ['ONSITE'],
  ONSITE: ['DIAGNOSED'],
  DIAGNOSED: ['REPAIRING', 'QUOTING'],
  QUOTING: ['REPAIRING', 'CLOSED'],
  REPAIRING: ['DONE', 'ONSITE'],
  DONE: ['VERIFIED'],
  VERIFIED: ['CLOSED'],
}
const nextStatuses = s => NEXT_MAP[s] || []

const load = async () => {
  loading.value = true
  try {
    const id = route.params.id
    task.value = await http.get(`/tasks/${id}`)
    engineers.value = await http.get('/engineers')
    try { cost.value = await http.get(`/cost/task/${id}`) } catch (e) { cost.value = null }
    try { reports.value = await http.get(`/reports/task/${id}`) } catch (e) { reports.value = [] }
    try { knowledgeHits.value = await http.get('/knowledge/search', { params: { taskId: id, limit: 5 } }) } catch (e) { knowledgeHits.value = [] }
    try { worklogs.value = await http.get(`/tasks/${id}/worklogs`) } catch (e) { worklogs.value = [] }
    try { diagnosisRecord.value = await http.get(`/tasks/${id}/diagnosis`) } catch (e) { diagnosisRecord.value = null }
    try { quotation.value = await http.get(`/tasks/${id}/quotation`) } catch (e) { quotation.value = null }
    try { acceptance.value = await http.get(`/tasks/${id}/acceptance`) } catch (e) { acceptance.value = null }
  } finally { loading.value = false }
}

const doDispatch = async () => {
  if (!pickEngineer.value) return
  await http.post(`/tasks/${task.value.id}/dispatch`, { engineerId: pickEngineer.value })
  ElMessage.success('派工成功'); dispatchDlg.value = false; pickEngineer.value = null; load()
}
const doTransition = async (toStatus) => {
  await http.post(`/tasks/${task.value.id}/transition`, { toStatus }); ElMessage.success('状态已推进'); load()
}
const doCancel = async () => {
  try {
    const { value } = await ElMessageBox.prompt('请输入取消原因', '取消任务', { inputType: 'textarea', confirmButtonText: '确认取消', cancelButtonText: '放弃', type: 'warning' })
    await http.post(`/tasks/${task.value.id}/cancel`, { reason: value || '' })
    ElMessage.success('已取消'); load()
  } catch { /* user cancelled prompt */ }
}
const runDiagnose = async () => {
  aiLoading.value = true
  try {
    const [brand, ...rest] = (task.value.instrumentLabel || '').split(' ')
    const model = rest.join(' ')
    const resp = await http.post('/ai/diagnose', { brand: brand || '未知', model: model || '未知', symptom: task.value.faultDesc })
    diagnosis.value = resp.data
  } catch (e) { ElMessage.error('AI 诊断失败') } finally { aiLoading.value = false }
}
const eventLabel = e => ({ DEPART: '出发', ARRIVE: '到达', START_WORK: '开工', LEAVE: '离开', PAUSE: '暂停', RESUME: '继续' }[e] || e)
const doCheckin = async (eventType) => {
  await http.post(`/tasks/${task.value.id}/checkin`, { eventType })
  ElMessage.success('已' + eventLabel(eventType)); load()
}
const doAddExpense = async () => {
  await http.post(`/cost/task/${task.value.id}/expense`, { ...expense, engineerId: task.value.primaryEngineerId || 1, engineerName: task.value.primaryEngineerName || '工程师' })
  ElMessage.success('差旅已提交'); addExpenseDlg.value = false; expense.amount = '0'; expense.remark = ''; load()
}
const genReport = async () => {
  reportLoading.value = true
  try {
    await http.post(`/reports/task/${task.value.id}/generate`)
    ElMessage.success(knowledgeHits.value.length ? 'AI 报告已生成，并已引用知识库' : 'AI 报告已生成'); load()
  } catch (e) { ElMessage.error('报告生成失败') } finally { reportLoading.value = false }
}
const openReportEdit = (report) => {
  reportEditing.value = report
  reportEditForm.title = report.title || ''
  reportEditForm.contentMd = report.contentMd || ''
  reportEditDlg.value = true
}
const saveReportEdit = async () => {
  if (!reportEditForm.title.trim()) { ElMessage.warning('请输入报告标题'); return }
  if (!reportEditForm.contentMd.trim()) { ElMessage.warning('请输入报告正文'); return }
  reportEditSaving.value = true
  try {
    await http.put(`/reports/${reportEditing.value.id}`, {
      title: reportEditForm.title.trim(),
      contentMd: reportEditForm.contentMd,
    })
    ElMessage.success('报告已保存')
    reportEditDlg.value = false
    await load()
  } finally { reportEditSaving.value = false }
}
const markReportSent = async (report) => {
  try {
    await ElMessageBox.confirm('确认已将该服务报告发送给客户？', '标记已发送', { type: 'warning' })
  } catch (_) { return }
  await http.post(`/reports/${report.id}/mark-sent`)
  ElMessage.success('已记录发送时间')
  await load()
}
const downloadReportDocx = async (report) => {
  try {
    const res = await httpGetBlob(`/reports/${report.id}/docx`)
    const blob = new Blob([res.data], { type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' })
    triggerDownload(blob, `${safeFileName(report.title || '服务报告')}-v${report.version || 1}.docx`)
  } catch (e) { ElMessage.error('报告下载失败') }
}
function triggerDownload(blob, filename) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}
function safeFileName(name) {
  return String(name || 'report').replace(/[\\/:*?"<>|]/g, '_')
}

onMounted(load)
</script>
<style>
.cause-item { padding: 8px 0; border-bottom: 1px dashed var(--rms-c-border); }
.cause-item:last-child { border-bottom: 0; }
.cause-item .conf { color: var(--rms-c-text-weak); font-size: 12px; margin-left: 8px; }
.cause-item .steps { color: var(--rms-c-text-sub); font-size: 12px; margin-top: 4px; line-height: 1.6; }
.knowledge-hit { padding: 10px 0; border-bottom: 1px dashed var(--rms-c-border); }
.knowledge-hit:last-child { border-bottom: 0; }
.knowledge-title { display: flex; align-items: center; gap: 6px; line-height: 1.5; }
.knowledge-title b { flex: 1; min-width: 0; }
.knowledge-score { color: var(--rms-c-text-weak); font-size: 12px; }
.knowledge-meta { color: var(--rms-c-text-weak); font-size: 12px; margin-top: 4px; }
.knowledge-summary { color: var(--rms-c-text-sub); font-size: 12px; line-height: 1.6; margin-top: 4px; }
</style>
