<template>
  <view class="page">
    <view v-if="loading" class="loading">加载中…</view>
    <view v-else-if="!task" class="loading">任务不存在</view>

    <template v-else>
      <!-- 头部 -->
      <view class="head">
        <view class="task-no">{{ task.taskNo }}</view>
        <view class="meta">
          <text class="tag" :class="'tag-' + tagTypeOf(task.status)">{{ taskStatusLabel(task.status) }}</text>
          <text class="type">{{ taskTypeLabel(task.taskType) }}</text>
          <text v-if="task.priority === 'URGENT'" class="prio urgent">紧急</text>
          <text v-else-if="task.priority === 'CRITICAL'" class="prio critical">重大</text>
        </view>
      </view>

      <!-- 基本信息 -->
      <view class="card">
        <view class="row"><text class="lbl">客户</text><text class="val">{{ task.customerName || '—' }}</text></view>
        <view class="row"><text class="lbl">仪器</text><text class="val">{{ instrumentLabel }}</text></view>
        <view class="row"><text class="lbl">工程师</text><text class="val">{{ task.primaryEngineerName || '—' }}</text></view>
        <view class="row"><text class="lbl">来源</text><text class="val">{{ sourceLabel(task.source) }}</text></view>
        <view class="row" v-if="task.slaArriveDeadline"><text class="lbl">到场截止</text><text class="val">{{ fmtTime(task.slaArriveDeadline) }}</text></view>
      </view>

      <!-- 故障描述 -->
      <view class="card">
        <view class="card-title">故障描述</view>
        <view class="fault">{{ task.faultDesc || '—' }}</view>
      </view>

      <!-- 签到打卡时间线 -->
      <view class="card" v-if="checkins.length > 0">
        <view class="card-title">打卡记录</view>
        <view class="timeline">
          <view v-for="(c, idx) in checkins" :key="c.id" class="tl-item" :class="{ active: idx === checkins.length - 1 }">
            <view class="tl-dot"></view>
            <view class="tl-content">
              <view class="tl-head">
                <text class="tl-type">{{ checkinLabel(c.eventType) }}</text>
                <text class="tl-time">{{ fmtTime(c.eventTime) }}</text>
              </view>
              <text v-if="c.lng && c.lat" class="tl-gps">GPS: {{ c.lng }}, {{ c.lat }}</text>
              <text v-if="c.note" class="tl-note">{{ c.note }}</text>
            </view>
          </view>
        </view>
      </view>

      <!-- 签到打卡 + 状态推进 -->
      <view class="card">
        <view class="card-title">操作</view>
        <view class="action-row">
          <button
            v-if="task.status === 'NEW' && auth.isBoss"
            class="btn primary"
            @click="dispatch"
          >派给我</button>

          <button
            v-if="task.status === 'DISPATCHED'"
            class="btn primary"
            :loading="checkinLoading"
            @click="doCheckin('DEPART')"
          >出发</button>

          <button
            v-if="task.status === 'EN_ROUTE'"
            class="btn primary"
            :loading="checkinLoading"
            @click="doCheckin('ARRIVE')"
          >到达</button>

          <button
            v-if="task.status === 'ONSITE' || task.status === 'DIAGNOSED' || task.status === 'REPAIRING'"
            class="btn ghost"
            :loading="checkinLoading"
            @click="doCheckin(isPaused ? 'RESUME' : 'PAUSE')"
          >{{ isPaused ? '继续' : '暂停' }}</button>

          <button
            v-if="task.status === 'DIAGNOSED' || task.status === 'REPAIRING'"
            class="btn primary"
            @click="advance"
          >推进到 {{ taskStatusLabel(nextStatus) }}</button>

          <button
            v-if="task.status === 'ONSITE'"
            class="btn primary"
            @click="openDiagnosisDlg"
          >填写诊断</button>

          <button
            v-if="canRegisterCost"
            class="btn ghost"
            @click="expenseDlg = true"
          >登记费用</button>

          <button
            v-if="canRegisterCost"
            class="btn ghost"
            @click="openPartsDlg"
          >登记配件</button>

          <button
            v-if="canRegisterCost"
            class="btn ghost"
            @click="goProcurement"
          >申请采购</button>

          <button
            v-if="canRegisterCost"
            class="btn ghost"
            @click="capturePhoto"
          >拍照</button>

          <button
            v-if="canRegisterCost"
            class="btn ghost"
            @click="openSignature"
          >客户签字</button>
        </view>
      </view>

      <!-- 附件缩略图 -->
      <view class="card" v-if="attachments.length > 0">
        <view class="card-title">现场照片 / 签字({{ attachments.length }})</view>
        <view class="thumb-grid">
          <image
            v-for="(a, idx) in attachments"
            :key="idx"
            class="thumb"
            :src="a.url"
            mode="aspectFill"
            @click="previewAttachment(idx)"
          />
        </view>
      </view>

      <!-- 诊断记录 -->
      <view class="card" v-if="diagnosis || task.status !== 'NEW' && task.status !== 'DISPATCHED' && task.status !== 'EN_ROUTE'">
        <view class="card-title" @click="diagnosisExpanded = !diagnosisExpanded">
          诊断记录
          <text class="expand-arrow">{{ diagnosisExpanded ? '▲' : '▼' }}</text>
        </view>
        <template v-if="diagnosisExpanded">
          <view v-if="diagnosis">
            <view class="row"><text class="lbl">症状</text><text class="val">{{ diagnosis.symptom || '—' }}</text></view>
            <view class="row"><text class="lbl">原因</text><text class="val">{{ diagnosis.finalCause || '—' }}</text></view>
            <view class="row"><text class="lbl">方案</text><text class="val">{{ diagnosis.solution || '—' }}</text></view>
            <view class="row" v-if="diagnosis.recurrenceRisk"><text class="lbl">风险</text><text class="val">{{ diagnosis.recurrenceRisk }}</text></view>
          </view>
          <view v-else class="empty-hint">暂无诊断记录</view>
        </template>
      </view>

      <!-- 报价信息 (QUOTING 状态) -->
      <view class="card" v-if="quotation">
        <view class="card-title" @click="quotationExpanded = !quotationExpanded">
          报价信息
          <text class="tag tag-warn" style="margin-left:8rpx">{{ quotationStatusLabel(quotation.status) }}</text>
          <text class="expand-arrow">{{ quotationExpanded ? '▲' : '▼' }}</text>
        </view>
        <template v-if="quotationExpanded">
          <view class="row"><text class="lbl">报价单号</text><text class="val">{{ quotation.quoteNo || '—' }}</text></view>
          <view class="row"><text class="lbl">人工费</text><text class="val">¥{{ fmtMoney(quotation.laborAmount) }}</text></view>
          <view class="row"><text class="lbl">配件费</text><text class="val">¥{{ fmtMoney(quotation.partsAmount) }}</text></view>
          <view class="row"><text class="lbl">其他费用</text><text class="val">¥{{ fmtMoney(quotation.expenseAmount) }}</text></view>
          <view class="row total-row"><text class="lbl">合计</text><text class="val bold">¥{{ fmtMoney(quotation.totalAmount) }}</text></view>
          <view class="action-row" v-if="quotation.status === 'SENT' && (auth.isBoss || auth.isStaff)" style="margin-top:16rpx">
            <button class="btn primary" @click="approveQuotation">确认报价</button>
            <button class="btn ghost" @click="rejectQuotation">拒绝</button>
          </view>
        </template>
      </view>

      <!-- 工作日志 -->
      <view class="card" v-if="worklogs.length > 0 || canRegisterCost">
        <view class="card-title" @click="worklogExpanded = !worklogExpanded">
          工作日志 ({{ worklogs.length }})
          <text class="expand-arrow">{{ worklogExpanded ? '▲' : '▼' }}</text>
        </view>
        <template v-if="worklogExpanded">
          <view class="timeline" v-if="worklogs.length > 0">
            <view v-for="(w, idx) in worklogs" :key="w.id" class="tl-item" :class="{ active: idx === 0 }">
              <view class="tl-dot"></view>
              <view class="tl-content">
                <view class="tl-head">
                  <text class="tl-type">{{ worklogTypeLabel(w.logType) }}</text>
                  <text class="tl-time">{{ fmtTime(w.createdAt) }}</text>
                </view>
                <text v-if="w.content" class="tl-note">{{ w.content }}</text>
                <image v-if="w.fileUrl" :src="resolveUrl(w.fileUrl)" mode="aspectFill" class="worklog-img" @click="previewWorklogImg(w.fileUrl)" />
              </view>
            </view>
          </view>
          <view v-else class="empty-hint">暂无工作日志</view>
          <button v-if="canRegisterCost" class="btn ghost" style="margin-top:16rpx" @click="openWorklogDlg">添加日志</button>
        </template>
      </view>

      <!-- 验收信息 (DONE 状态) -->
      <view class="card" v-if="acceptance || task.status === 'DONE' || task.status === 'VERIFIED' || task.status === 'CLOSED'">
        <view class="card-title" @click="acceptanceExpanded = !acceptanceExpanded">
          验收信息
          <text class="expand-arrow">{{ acceptanceExpanded ? '▲' : '▼' }}</text>
        </view>
        <template v-if="acceptanceExpanded">
          <view v-if="acceptance">
            <view class="row"><text class="lbl">签字人</text><text class="val">{{ acceptance.customerSignerName || '—' }}</text></view>
            <view class="row"><text class="lbl">电话</text><text class="val">{{ acceptance.customerSignerPhone || '—' }}</text></view>
            <view class="row"><text class="lbl">评分</text><text class="val">{{ acceptance.rating ? acceptance.rating + ' 星' : '—' }}</text></view>
            <view class="row" v-if="acceptance.comment"><text class="lbl">评价</text><text class="val">{{ acceptance.comment }}</text></view>
          </view>
          <view v-else-if="task.status === 'DONE'">
            <view class="empty-hint">待客户验收签字</view>
            <button class="btn primary" style="margin-top:16rpx" @click="openAcceptanceDlg">提交验收</button>
          </view>
          <view v-else class="empty-hint">暂无验收信息</view>
        </template>
      </view>

      <!-- 成本记录 -->
      <view class="card">
        <view class="card-title" @click="costExpanded = !costExpanded">
          成本记录
          <text class="expand-arrow">{{ costExpanded ? '▲' : '▼' }}</text>
        </view>
        <view class="cost-row" v-if="cost.summary">
          <text class="cost-lbl">人工</text><text class="cost-val">¥{{ fmtMoney(cost.summary.laborCost) }}</text>
        </view>
        <view class="cost-row" v-if="cost.summary">
          <text class="cost-lbl">配件(合同承担)</text><text class="cost-val">¥{{ fmtMoney(cost.summary.partsCostBear) }}</text>
        </view>
        <view class="cost-row" v-if="cost.summary">
          <text class="cost-lbl">配件(客户付)</text><text class="cost-val">¥{{ fmtMoney(cost.summary.partsCostBillable) }}</text>
        </view>
        <view class="cost-row" v-if="cost.summary">
          <text class="cost-lbl">费用</text><text class="cost-val">¥{{ fmtMoney(cost.summary.expenseCost) }}</text>
        </view>
        <view class="cost-row total" v-if="cost.summary">
          <text class="cost-lbl">合计</text><text class="cost-val">¥{{ fmtMoney(cost.summary.totalCost) }}</text>
        </view>
        <view v-if="!cost.summary" class="empty-hint">还未开工,暂无成本数据</view>

        <!-- 可展开的明细 -->
        <template v-if="costExpanded && cost.summary">
          <!-- 工时明细 -->
          <view v-if="cost.timesheet && cost.timesheet.length > 0" class="detail-section">
            <text class="detail-title">工时明细</text>
            <view v-for="ts in cost.timesheet" :key="ts.id" class="detail-item">
              <text class="detail-main">{{ checkinLabel(ts.eventType) }} · {{ fmtTime(ts.eventTime) }}</text>
              <text v-if="ts.note" class="detail-sub">{{ ts.note }}</text>
            </view>
          </view>
          <!-- 配件明细 -->
          <view v-if="cost.partsUsage && cost.partsUsage.length > 0" class="detail-section">
            <text class="detail-title">配件明细</text>
            <view v-for="pu in cost.partsUsage" :key="pu.id" class="detail-item">
              <text class="detail-main">{{ pu.partsName || '配件' }} × {{ pu.qty }}</text>
              <text class="detail-sub">¥{{ fmtMoney(pu.totalCost) }} · {{ pu.costOwner === 'CONTRACT' ? '合同承担' : '客户付费' }}</text>
            </view>
          </view>
          <!-- 费用明细 -->
          <view v-if="cost.expenses && cost.expenses.length > 0" class="detail-section">
            <text class="detail-title">费用明细</text>
            <view v-for="ex in cost.expenses" :key="ex.id" class="detail-item">
              <text class="detail-main">{{ expenseTypeLabel(ex.expenseType) }} · ¥{{ fmtMoney(ex.amount) }}</text>
              <text class="detail-sub">{{ approvalStatusLabel(ex.approvalStatus) }}{{ ex.remark ? ' · ' + ex.remark : '' }}</text>
            </view>
          </view>
        </template>
      </view>
    </template>

    <!-- 登记费用 弹窗 -->
    <view v-if="expenseDlg" class="modal-mask" @click="closeExpenseDlg">
      <view class="modal-sheet" @click.stop>
        <view class="modal-title">登记费用</view>
        <view class="form-row">
          <text class="form-label">类型</text>
          <picker :value="expenseTypeIdx" :range="EXPENSE_TYPES" range-key="label" @change="e => expenseTypeIdx = +e.detail.value">
            <view class="picker-trigger">{{ EXPENSE_TYPES[expenseTypeIdx].label }}</view>
          </picker>
        </view>
        <view class="form-row">
          <text class="form-label">金额(元)</text>
          <input type="digit" class="form-input" v-model="expenseForm.amount" placeholder="例如 35.50" />
        </view>
        <view class="form-row">
          <text class="form-label">备注</text>
          <input class="form-input" v-model="expenseForm.remark" placeholder="选填,如打车地址、说明" />
        </view>
        <view class="modal-hint">小于等于 50 元自动通过,大于 50 元需老板审批</view>
        <view class="modal-actions">
          <button class="btn ghost" size="mini" @click="closeExpenseDlg">取消</button>
          <button class="btn primary" size="mini" :disabled="submitting" @click="submitExpense">提交</button>
        </view>
      </view>
    </view>

    <!-- 客户签字 弹窗 -->
    <view v-if="signDlg" class="modal-mask" @click="closeSignature">
      <view class="modal-sheet sign-sheet" @click.stop>
        <view class="modal-title">客户签字</view>
        <view class="sign-tip">请客户在下方空白处签名</view>
        <canvas
          canvas-id="sig-canvas"
          id="sig-canvas"
          class="sign-canvas"
          disable-scroll
          @touchstart="onSigStart"
          @touchmove="onSigMove"
          @touchend="onSigEnd"
        ></canvas>
        <view class="modal-actions">
          <button class="btn ghost" size="mini" @click="clearSignature">清除</button>
          <button class="btn ghost" size="mini" @click="closeSignature">取消</button>
          <button class="btn primary" size="mini" :disabled="submitting || !sigHasInk" @click="submitSignature">保存</button>
        </view>
      </view>
    </view>

    <!-- 登记配件 弹窗 -->
    <view v-if="partsDlg" class="modal-mask" @click="closePartsDlg">
      <view class="modal-sheet" @click.stop>
        <view class="modal-title">登记配件用量</view>
        <view class="form-row">
          <text class="form-label">配件</text>
          <picker
            :value="partsIdx"
            :range="partsOptions"
            range-key="label"
            @change="e => partsIdx = +e.detail.value"
          >
            <view class="picker-trigger">{{ partsOptions[partsIdx]?.label || '请选择' }}</view>
          </picker>
        </view>
        <view class="form-row">
          <text class="form-label">数量</text>
          <input type="digit" class="form-input" v-model="partsForm.qty" placeholder="例如 1" />
        </view>
        <view class="form-row">
          <text class="form-label">费用归属</text>
          <radio-group @change="e => partsForm.costOwner = e.detail.value">
            <label class="radio-lbl">
              <radio value="CONTRACT" :checked="partsForm.costOwner === 'CONTRACT'" /> 合同承担
            </label>
            <label class="radio-lbl">
              <radio value="CUSTOMER" :checked="partsForm.costOwner === 'CUSTOMER'" /> 客户付费
            </label>
          </radio-group>
        </view>
        <view class="form-row">
          <text class="form-label">备注</text>
          <input class="form-input" v-model="partsForm.remark" placeholder="选填" />
        </view>
        <view class="modal-actions">
          <button class="btn ghost" size="mini" @click="closePartsDlg">取消</button>
          <button class="btn primary" size="mini" :disabled="submitting" @click="submitPartsUsage">提交</button>
        </view>
      </view>
    </view>

    <!-- 诊断填写 弹窗 -->
    <view v-if="diagnosisDlg" class="modal-mask" @click="closeDiagnosisDlg">
      <view class="modal-sheet" @click.stop>
        <view class="modal-title">填写诊断</view>
        <view class="form-row" style="flex-direction:column;align-items:stretch">
          <text class="form-label">症状描述 *</text>
          <textarea class="form-textarea" v-model="diagnosisForm.symptom" placeholder="描述故障现象（至少10字）" maxlength="500" />
        </view>
        <button class="btn ghost" size="mini" style="margin:12rpx 0" :loading="aiLoading" @click="aiDiagnose">AI 辅助诊断</button>
        <view v-if="aiSuggestions.length > 0" class="ai-suggestions">
          <text class="ai-title">AI 建议原因：</text>
          <view v-for="(s, i) in aiSuggestions" :key="i" class="ai-item" @click="diagnosisForm.finalCause = s">
            <text>{{ i + 1 }}. {{ s }}</text>
          </view>
        </view>
        <view class="form-row" style="flex-direction:column;align-items:stretch">
          <text class="form-label">最终原因 *</text>
          <textarea class="form-textarea" v-model="diagnosisForm.finalCause" placeholder="确定的故障原因" maxlength="300" />
        </view>
        <view class="form-row" style="flex-direction:column;align-items:stretch">
          <text class="form-label">解决方案 *</text>
          <textarea class="form-textarea" v-model="diagnosisForm.solution" placeholder="维修方案" maxlength="500" />
        </view>
        <view class="form-row" style="flex-direction:column;align-items:stretch">
          <text class="form-label">复发风险</text>
          <textarea class="form-textarea" v-model="diagnosisForm.recurrenceRisk" placeholder="可选" maxlength="300" />
        </view>
        <view class="modal-actions">
          <button class="btn ghost" size="mini" @click="closeDiagnosisDlg">取消</button>
          <button class="btn primary" size="mini" :disabled="submitting" @click="submitDiagnosis">提交</button>
        </view>
      </view>
    </view>

    <!-- 添加工作日志 弹窗 -->
    <view v-if="worklogDlg" class="modal-mask" @click="closeWorklogDlg">
      <view class="modal-sheet" @click.stop>
        <view class="modal-title">添加工作日志</view>
        <view class="form-row" style="flex-direction:column;align-items:stretch">
          <text class="form-label">内容</text>
          <textarea class="form-textarea" v-model="worklogForm.content" placeholder="描述工作内容" maxlength="500" />
        </view>
        <view class="form-row" v-if="worklogForm.fileUrl">
          <text class="form-label">照片</text>
          <image :src="resolveUrl(worklogForm.fileUrl)" mode="aspectFill" class="worklog-thumb" />
        </view>
        <view class="action-row" style="margin:12rpx 0">
          <button class="btn ghost" size="mini" @click="chooseWorklogPhoto">拍照/选图</button>
        </view>
        <view class="modal-actions">
          <button class="btn ghost" size="mini" @click="closeWorklogDlg">取消</button>
          <button class="btn primary" size="mini" :disabled="submitting" @click="submitWorklog">提交</button>
        </view>
      </view>
    </view>

    <!-- 验收签字 弹窗 -->
    <view v-if="acceptanceDlg" class="modal-mask" @click="closeAcceptanceDlg">
      <view class="modal-sheet sign-sheet" @click.stop>
        <view class="modal-title">验收签字</view>
        <view class="form-row">
          <text class="form-label">签字人</text>
          <input class="form-input" v-model="acceptanceForm.signerName" placeholder="客户姓名" />
        </view>
        <view class="form-row">
          <text class="form-label">电话</text>
          <input class="form-input" v-model="acceptanceForm.signerPhone" placeholder="联系电话" type="number" />
        </view>
        <view class="form-row">
          <text class="form-label">评分</text>
          <view class="rating-row">
            <text v-for="i in 5" :key="i" class="star" :class="{ active: i <= acceptanceForm.rating }" @click="acceptanceForm.rating = i">★</text>
          </view>
        </view>
        <view class="form-row" style="flex-direction:column;align-items:stretch">
          <text class="form-label">评价</text>
          <textarea class="form-textarea" v-model="acceptanceForm.comment" placeholder="可选评价" maxlength="300" />
        </view>
        <view class="sign-tip">请客户在下方签名</view>
        <canvas
          canvas-id="accept-sig-canvas"
          id="accept-sig-canvas"
          class="sign-canvas"
          disable-scroll
          @touchstart="onAcceptSigStart"
          @touchmove="onAcceptSigMove"
          @touchend="onAcceptSigEnd"
        ></canvas>
        <view class="modal-actions">
          <button class="btn ghost" size="mini" @click="clearAcceptSignature">清除</button>
          <button class="btn ghost" size="mini" @click="closeAcceptanceDlg">取消</button>
          <button class="btn primary" size="mini" :disabled="submitting || !acceptSigHasInk" @click="submitAcceptance">提交验收</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import http from '../../api/http'
import { useAuthStore } from '../../stores/auth'
import { taskStatusLabel, taskTypeLabel } from '../../constants/status'

const auth = useAuthStore()
const loading = ref(false)
const submitting = ref(false)
const task = ref(null)
const cost = ref({ summary: null, timesheet: [], expenses: [], partsUsage: [] })
const checkins = ref([])
const checkinLoading = ref(false)

const taskId = ref(null)

// ---- 展开状态 ----
const costExpanded = ref(false)
const diagnosisExpanded = ref(true)
const quotationExpanded = ref(true)
const worklogExpanded = ref(false)
const acceptanceExpanded = ref(true)

// ---- 诊断 ----
const diagnosis = ref(null)
const diagnosisDlg = ref(false)
const aiLoading = ref(false)
const aiSuggestions = ref([])
const diagnosisForm = reactive({ symptom: '', finalCause: '', solution: '', recurrenceRisk: '' })

// ---- 报价 ----
const quotation = ref(null)

// ---- 工作日志 ----
const worklogs = ref([])
const worklogDlg = ref(false)
const worklogForm = reactive({ content: '', fileUrl: '' })

// ---- 验收 ----
const acceptance = ref(null)
const acceptanceDlg = ref(false)
const acceptanceForm = reactive({ signerName: '', signerPhone: '', rating: 5, comment: '' })
const acceptSigHasInk = ref(false)
let acceptSigCtx = null
let acceptSigLastX = 0
let acceptSigLastY = 0

// ---- 登记费用 ----
const EXPENSE_TYPES = [
  { value: 'TRANSPORT', label: '交通' },
  { value: 'MEAL', label: '餐补' },
  { value: 'LODGING', label: '住宿' },
  { value: 'POSTAGE', label: '邮寄' },
  { value: 'OTHER', label: '其它' },
]
const expenseDlg = ref(false)
const expenseTypeIdx = ref(0)
const expenseForm = reactive({ amount: '', remark: '' })

// ---- 登记配件 ----
const partsDlg = ref(false)
const partsOptions = ref([{ label: '加载中…', value: 0 }])
const partsIdx = ref(0)
const partsForm = reactive({ qty: '1', costOwner: 'CONTRACT', remark: '' })

// ---- 附件 ----
const attachments = ref([])

// ---- 签字 ----
const signDlg = ref(false)
const sigHasInk = ref(false)
let sigCtx = null
let sigLastX = 0
let sigLastY = 0

onLoad((query) => {
  taskId.value = query.id
})

onShow(() => {
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  if (taskId.value) load()
})

async function load() {
  loading.value = true
  try {
    const [t, c, ci, wl, diag, quot, acc] = await Promise.all([
      http.get('/tasks/' + taskId.value),
      http.get('/cost/task/' + taskId.value).catch(() => null),
      http.get('/tasks/' + taskId.value + '/checkins').catch(() => []),
      http.get('/tasks/' + taskId.value + '/worklogs').catch(() => []),
      http.get('/tasks/' + taskId.value + '/diagnosis').catch(() => null),
      http.get('/tasks/' + taskId.value + '/quotation').catch(() => null),
      http.get('/tasks/' + taskId.value + '/acceptance').catch(() => null),
    ])
    task.value = t
    cost.value = c || { summary: null, timesheet: [], expenses: [], partsUsage: [] }
    checkins.value = Array.isArray(ci) ? ci : (ci?.list || [])
    worklogs.value = Array.isArray(wl) ? wl : (wl?.list || [])
    diagnosis.value = diag
    quotation.value = quot
    acceptance.value = acc
  } finally {
    loading.value = false
  }
}

const instrumentLabel = computed(() => {
  if (task.value?.instrumentLabel) return task.value.instrumentLabel
  if (task.value?.instrumentId) return '#' + task.value.instrumentId
  return '—'
})

const nextStatus = computed(() => ({
  DISPATCHED: 'EN_ROUTE',
  EN_ROUTE: 'ONSITE',
  ONSITE: 'DIAGNOSED',
  DIAGNOSED: 'REPAIRING',
  QUOTING: 'REPAIRING',
  REPAIRING: 'DONE',
  DONE: 'VERIFIED',
  VERIFIED: 'CLOSED',
}[task.value?.status]))

const canAdvance = computed(() => !!nextStatus.value && !isTerminalFor(task.value?.status))
const isPaused = computed(() => {
  if (!checkins.value.length) return false
  return checkins.value[checkins.value.length - 1].eventType === 'PAUSE'
})
const canRegisterCost = computed(() => ['ONSITE', 'DIAGNOSED', 'REPAIRING', 'DONE'].includes(task.value?.status))

function isTerminalFor(s) {
  return s === 'CLOSED' || s === 'CANCELLED'
}

function tagTypeOf(s) {
  return ({
    NEW: 'info', DISPATCHED: 'warn', EN_ROUTE: 'warn',
    ONSITE: 'primary', DIAGNOSED: 'primary', QUOTING: 'warn', REPAIRING: 'primary',
    DONE: 'success', VERIFIED: 'success', CLOSED: 'info',
    CANCELLED: 'danger',
  })[s] || ''
}

function sourceLabel(s) {
  return ({ CUSTOMER: '客户报修', QR: '扫码自助', PLAN: '计划生成', STAFF: '后勤录入', PROACTIVE: '工程师发现' })[s] || s || '—'
}
function checkinLabel(s) {
  return ({ DEPART: '出发', ARRIVE: '到达', START_WORK: '开工', PAUSE: '暂停', RESUME: '继续', LEAVE: '离开' })[s] || s || '—'
}
function worklogTypeLabel(s) {
  return ({ PHOTO: '照片', VIDEO: '视频', TEXT: '文字', CHECKIN: '签到', VOICE: '语音' })[s] || s || '—'
}
function expenseTypeLabel(s) {
  return ({ TRANSPORT: '交通', MEAL: '餐补', LODGING: '住宿', POSTAGE: '邮寄', TOLL: '高速费', OTHER: '其它' })[s] || s || '—'
}
function approvalStatusLabel(s) {
  return ({ PENDING: '待审批', APPROVED: '已通过', REJECTED: '已拒绝' })[s] || s || '—'
}
function quotationStatusLabel(s) {
  return ({ DRAFT: '草稿', SENT: '待确认', CUSTOMER_APPROVED: '已确认', REJECTED: '已拒绝' })[s] || s || '—'
}

function fmtTime(iso) {
  if (!iso) return ''
  return String(iso).replace('T', ' ').substring(0, 16)
}
function fmtMoney(n) {
  return Number(n || 0).toFixed(2)
}
function resolveUrl(relUrl) {
  if (!relUrl) return ''
  const m = relUrl.match(/\/files\/tasks\/(\d+)\/(.+)$/)
  if (m) return `/api/tasks/${m[1]}/files/${m[2]}`
  return relUrl
}

// ---- 状态推进 ----
async function dispatch() {
  let list = []
  try {
    list = await http.get('/engineers', { status: 'ACTIVE' })
  } catch (_) {}
  if (!list.length) {
    uni.showToast({ title: '暂无可派工程师', icon: 'none' })
    return
  }
  try {
    const { tapIndex } = await new Promise((resolve, reject) => {
      uni.showActionSheet({
        itemList: list.map(e => e.realName || e.name || `#${e.id}`),
        success: resolve,
        fail: reject,
      })
    })
    const engineerId = list[tapIndex]?.id
    if (!engineerId) return
    await http.post(`/tasks/${taskId.value}/dispatch`, { engineerId })
    uni.showToast({ title: '已派工', icon: 'success' })
    await load()
  } catch (_) {}
}

async function advance() {
  if (!nextStatus.value) return
  try {
    await http.post(`/tasks/${taskId.value}/transition`, { toStatus: nextStatus.value })
    uni.showToast({ title: '已推进', icon: 'success' })
    await load()
  } catch (_) {}
}

// ---- 签到打卡 ----
async function doCheckin(eventType) {
  checkinLoading.value = true
  try {
    let lng = null, lat = null, accuracy = null
    try {
      const loc = await new Promise((resolve, reject) => {
        uni.getLocation({ type: 'gcj02', success: resolve, fail: reject })
      })
      lng = loc.longitude; lat = loc.latitude; accuracy = loc.accuracy
    } catch (gpsErr) {
      const { confirm } = await new Promise(resolve => {
        uni.showModal({ title: 'GPS 获取失败', content: '无法获取位置信息，是否手动打卡？', confirmText: '手动打卡', cancelText: '取消', success: resolve })
      })
      if (!confirm) return
      await http.post(`/tasks/${taskId.value}/checkin`, { eventType, note: '手动打卡(GPS不可用)' })
      uni.showToast({ title: checkinLabel(eventType) + '成功', icon: 'success' })
      await load()
      return
    }

    const gpsNote = `经度: ${lng?.toFixed(6)}, 纬度: ${lat?.toFixed(6)}, 精度: ${accuracy?.toFixed(0)}m`
    const { confirm } = await new Promise(resolve => {
      uni.showModal({ title: '确认' + checkinLabel(eventType), content: gpsNote + (accuracy > 500 ? '\n\n注意: GPS 精度较低，距离较远' : ''), confirmText: '确认', cancelText: '取消', success: resolve })
    })
    if (!confirm) return

    await http.post(`/tasks/${taskId.value}/checkin`, { eventType, lng, lat, accuracyMeters: accuracy })
    uni.showToast({ title: checkinLabel(eventType) + '成功', icon: 'success' })
    await load()
  } catch (_) {} finally { checkinLoading.value = false }
}

// ---- 诊断 ----
function openDiagnosisDlg() {
  if (diagnosis.value) {
    diagnosisForm.symptom = diagnosis.value.symptom || ''
    diagnosisForm.finalCause = diagnosis.value.finalCause || ''
    diagnosisForm.solution = diagnosis.value.solution || ''
    diagnosisForm.recurrenceRisk = diagnosis.value.recurrenceRisk || ''
  }
  aiSuggestions.value = []
  diagnosisDlg.value = true
}
function closeDiagnosisDlg() { diagnosisDlg.value = false }

async function aiDiagnose() {
  if (!diagnosisForm.symptom || diagnosisForm.symptom.length < 5) {
    uni.showToast({ title: '请先输入症状描述', icon: 'none' })
    return
  }
  aiLoading.value = true
  try {
    const res = await http.post('/ai/diagnose', {
      brand: task.value?.instrumentLabel?.split(' ')[0] || '',
      model: task.value?.instrumentLabel?.split(' ')[1] || '',
      symptom: diagnosisForm.symptom,
    })
    aiSuggestions.value = res?.causes || res?.suggestions || []
    if (aiSuggestions.value.length === 0) {
      uni.showToast({ title: 'AI 未返回建议', icon: 'none' })
    }
  } catch (_) {} finally { aiLoading.value = false }
}

async function submitDiagnosis() {
  if (diagnosisForm.symptom.length < 10) {
    uni.showToast({ title: '症状描述至少10字', icon: 'none' }); return
  }
  if (!diagnosisForm.finalCause || !diagnosisForm.solution) {
    uni.showToast({ title: '请填写原因和方案', icon: 'none' }); return
  }
  submitting.value = true
  try {
    await http.post(`/tasks/${taskId.value}/diagnosis`, { ...diagnosisForm })
    uni.showToast({ title: '诊断已提交', icon: 'success' })
    closeDiagnosisDlg()
    // ONSITE → DIAGNOSED
    if (task.value?.status === 'ONSITE') {
      await http.post(`/tasks/${taskId.value}/transition`, { toStatus: 'DIAGNOSED' })
    }
    await load()
  } finally { submitting.value = false }
}

// ---- 报价 ----
async function approveQuotation() {
  const { confirm } = await new Promise(resolve => {
    uni.showModal({ title: '确认报价', content: '确认接受此报价？', success: resolve })
  })
  if (!confirm) return
  try {
    await http.post(`/quotations/${quotation.value.id}/customer-approve`, { confirmedBy: auth.displayName || '客户' })
    uni.showToast({ title: '已确认', icon: 'success' })
    await load()
  } catch (_) {}
}

async function rejectQuotation() {
  const { confirm, content } = await new Promise(resolve => {
    uni.showModal({ title: '拒绝报价', content: '', editable: true, placeholderText: '请输入拒绝原因', success: resolve })
  })
  if (!confirm) return
  try {
    await http.post(`/quotations/${quotation.value.id}/reject`, { reason: content || '' })
    uni.showToast({ title: '已拒绝', icon: 'success' })
    await load()
  } catch (_) {}
}

// ---- 工作日志 ----
function openWorklogDlg() {
  worklogForm.content = ''
  worklogForm.fileUrl = ''
  worklogDlg.value = true
}
function closeWorklogDlg() { worklogDlg.value = false }

function chooseWorklogPhoto() {
  uni.chooseImage({
    count: 1, sourceType: ['camera', 'album'], sizeType: ['compressed'],
    success: async (res) => {
      const filePath = res.tempFilePaths[0]
      uni.showLoading({ title: '上传中…' })
      try {
        const token = uni.getStorageSync('rms.token')
        const url = `/api/tasks/${taskId.value}/attachments`
        const uploadRes = await new Promise((resolve, reject) => {
          uni.uploadFile({
            url, filePath, name: 'file', formData: { category: 'worklog' },
            header: token ? { Authorization: 'Bearer ' + token } : {},
            success: resolve, fail: reject,
          })
        })
        const body = typeof uploadRes.data === 'string' ? JSON.parse(uploadRes.data) : uploadRes.data
        if (body?.code === 0 && body?.data) {
          worklogForm.fileUrl = body.data
        }
      } catch (_) {} finally { uni.hideLoading() }
    },
  })
}

function previewWorklogImg(fileUrl) {
  uni.previewImage({ urls: [resolveUrl(fileUrl)], current: resolveUrl(fileUrl) })
}

async function submitWorklog() {
  if (!worklogForm.content && !worklogForm.fileUrl) {
    uni.showToast({ title: '请输入内容或拍照', icon: 'none' }); return
  }
  submitting.value = true
  try {
    let lng = null, lat = null
    try {
      const loc = await new Promise((resolve, reject) => { uni.getLocation({ type: 'gcj02', success: resolve, fail: reject }) })
      lng = loc.longitude; lat = loc.latitude
    } catch (_) {}
    await http.post(`/tasks/${taskId.value}/worklogs`, {
      logType: worklogForm.fileUrl ? 'PHOTO' : 'TEXT',
      content: worklogForm.content,
      fileUrl: worklogForm.fileUrl,
      lng, lat,
    })
    uni.showToast({ title: '已添加', icon: 'success' })
    closeWorklogDlg()
    await load()
  } finally { submitting.value = false }
}

// ---- 验收 ----
function openAcceptanceDlg() {
  acceptanceForm.signerName = ''
  acceptanceForm.signerPhone = ''
  acceptanceForm.rating = 5
  acceptanceForm.comment = ''
  acceptSigHasInk.value = false
  acceptanceDlg.value = true
  setTimeout(() => {
    acceptSigCtx = uni.createCanvasContext('accept-sig-canvas')
    acceptSigCtx.setStrokeStyle('#000')
    acceptSigCtx.setLineWidth(3)
    acceptSigCtx.setLineCap('round')
    acceptSigCtx.setLineJoin('round')
    acceptSigCtx.draw()
  }, 100)
}
function closeAcceptanceDlg() { acceptanceDlg.value = false }
function clearAcceptSignature() {
  if (acceptSigCtx) { acceptSigCtx.clearRect(0, 0, 2000, 2000); acceptSigCtx.draw() }
  acceptSigHasInk.value = false
}
function onAcceptSigStart(e) {
  const p = e.changedTouches?.[0] || e.touches?.[0]
  if (!p || !acceptSigCtx) return
  acceptSigLastX = p.x; acceptSigLastY = p.y
}
function onAcceptSigMove(e) {
  const p = e.changedTouches?.[0] || e.touches?.[0]
  if (!p || !acceptSigCtx) return
  acceptSigCtx.beginPath()
  acceptSigCtx.moveTo(acceptSigLastX, acceptSigLastY)
  acceptSigCtx.lineTo(p.x, p.y)
  acceptSigCtx.stroke()
  acceptSigCtx.draw(true)
  acceptSigLastX = p.x; acceptSigLastY = p.y
  acceptSigHasInk.value = true
}
function onAcceptSigEnd() {}

async function submitAcceptance() {
  if (!acceptanceForm.signerName) {
    uni.showToast({ title: '请输入签字人姓名', icon: 'none' }); return
  }
  submitting.value = true
  try {
    // Upload signature
    let signatureUrl = ''
    const sigRes = await new Promise((resolve) => {
      uni.canvasToTempFilePath({
        canvasId: 'accept-sig-canvas', fileType: 'png',
        success: resolve, fail: () => resolve(null),
      })
    })
    if (sigRes?.tempFilePath) {
      const token = uni.getStorageSync('rms.token')
      const uploadRes = await new Promise((resolve, reject) => {
        uni.uploadFile({
          url: `/api/tasks/${taskId.value}/attachments`,
          filePath: sigRes.tempFilePath, name: 'file', formData: { category: 'signature' },
          header: token ? { Authorization: 'Bearer ' + token } : {},
          success: resolve, fail: reject,
        })
      })
      const body = typeof uploadRes.data === 'string' ? JSON.parse(uploadRes.data) : uploadRes.data
      if (body?.code === 0) signatureUrl = body.data
    }

    await http.post(`/tasks/${taskId.value}/acceptance`, {
      customerSignerName: acceptanceForm.signerName,
      customerSignerPhone: acceptanceForm.signerPhone,
      rating: acceptanceForm.rating,
      comment: acceptanceForm.comment,
      signatureUrl,
    })
    uni.showToast({ title: '验收已提交', icon: 'success' })
    closeAcceptanceDlg()
    await load()
  } finally { submitting.value = false }
}

// ---- 费用登记 ----
function closeExpenseDlg() {
  expenseDlg.value = false; expenseForm.amount = ''; expenseForm.remark = ''; expenseTypeIdx.value = 0
}
async function submitExpense() {
  const amt = Number(expenseForm.amount)
  if (!amt || amt <= 0) { uni.showToast({ title: '请输入正确金额', icon: 'none' }); return }
  submitting.value = true
  try {
    await http.post(`/cost/task/${taskId.value}/expense`, {
      expenseType: EXPENSE_TYPES[expenseTypeIdx.value].value, amount: amt, remark: expenseForm.remark || '',
    })
    uni.showToast({ title: '已提交', icon: 'success' })
    closeExpenseDlg(); await load()
  } finally { submitting.value = false }
}

// ---- 配件登记 ----
async function openPartsDlg() {
  partsDlg.value = true
  if (partsOptions.value.length <= 1 || partsOptions.value[0].label === '加载中…') {
    try {
      const d = await http.get('/inventory/parts', { page: 1, size: 200 })
      const rows = d?.list || []
      partsOptions.value = rows.length === 0
        ? [{ label: '(仓库无配件)', value: 0 }]
        : rows.map(r => ({ label: (r.parts?.name || r.parts?.partsNo || ('#' + r.parts?.id)) + (r.qty != null ? ` · 库存 ${r.qty}` : ''), value: r.parts?.id }))
    } catch (_) { partsOptions.value = [{ label: '(加载失败)', value: 0 }] }
  }
}
function closePartsDlg() { partsDlg.value = false; partsForm.qty = '1'; partsForm.costOwner = 'CONTRACT'; partsForm.remark = ''; partsIdx.value = 0 }
async function submitPartsUsage() {
  const partId = partsOptions.value[partsIdx.value]?.value
  if (!partId) { uni.showToast({ title: '请选择配件', icon: 'none' }); return }
  const qty = Number(partsForm.qty)
  if (!qty || qty <= 0) { uni.showToast({ title: '请输入正确数量', icon: 'none' }); return }
  submitting.value = true
  try {
    await http.post(`/cost/task/${taskId.value}/parts-usage`, { partsId: partId, qty, costOwner: partsForm.costOwner, remark: partsForm.remark || '' })
    uni.showToast({ title: '已登记', icon: 'success' })
    closePartsDlg(); await load()
  } finally { submitting.value = false }
}

function goProcurement() {
  uni.navigateTo({ url: `/pages/procurement/create?taskId=${taskId.value}&taskNo=${task.value?.taskNo || ''}` })
}

// ---- 拍照上传 ----
function capturePhoto() {
  uni.chooseImage({
    count: 3, sourceType: ['camera', 'album'], sizeType: ['compressed'],
    success: async (res) => {
      for (const filePath of res.tempFilePaths) {
        await uploadAttachment(filePath, 'photo')
      }
    },
    fail: (err) => { if (err.errMsg && !err.errMsg.includes('cancel')) uni.showToast({ title: '无法打开相机', icon: 'none' }) },
  })
}

function uploadAttachment(filePath, category) {
  return new Promise((resolve) => {
    const token = uni.getStorageSync('rms.token')
    uni.showLoading({ title: '上传中…' })
    uni.uploadFile({
      url: getUploadUrl(), filePath, name: 'file', formData: { category },
      header: token ? { Authorization: 'Bearer ' + token } : {},
      success: (res) => {
        uni.hideLoading()
        try {
          const body = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
          if (body?.code === 0 && body?.data) {
            attachments.value.push({ url: resolveUrl(body.data), category })
            uni.showToast({ title: category === 'photo' ? '已上传' : '已保存', icon: 'success' })
          } else { uni.showToast({ title: body?.msg || '上传失败', icon: 'none' }) }
        } catch (e) { uni.showToast({ title: '响应解析失败', icon: 'none' }) }
        resolve()
      },
      fail: () => { uni.hideLoading(); uni.showToast({ title: '上传失败', icon: 'none' }); resolve() },
    })
  })
}

function getUploadUrl() {
  // #ifdef APP-PLUS
  return `http://www.cmuzi.com:5173/api/tasks/${taskId.value}/attachments`
  // #endif
  // #ifdef H5
  return `/api/tasks/${taskId.value}/attachments`
  // #endif
}

function previewAttachment(idx) {
  uni.previewImage({ urls: attachments.value.map(a => a.url), current: attachments.value[idx].url })
}

// ---- 客户签字 ----
function openSignature() {
  signDlg.value = true; sigHasInk.value = false
  setTimeout(() => {
    sigCtx = uni.createCanvasContext('sig-canvas')
    sigCtx.setStrokeStyle('#000'); sigCtx.setLineWidth(3); sigCtx.setLineCap('round'); sigCtx.setLineJoin('round'); sigCtx.draw()
  }, 100)
}
function closeSignature() { signDlg.value = false }
function clearSignature() { if (sigCtx) { sigCtx.clearRect(0, 0, 2000, 2000); sigCtx.draw() }; sigHasInk.value = false }
function onSigStart(e) { const p = e.changedTouches?.[0] || e.touches?.[0]; if (!p || !sigCtx) return; sigLastX = p.x; sigLastY = p.y }
function onSigMove(e) {
  const p = e.changedTouches?.[0] || e.touches?.[0]; if (!p || !sigCtx) return
  sigCtx.beginPath(); sigCtx.moveTo(sigLastX, sigLastY); sigCtx.lineTo(p.x, p.y); sigCtx.stroke(); sigCtx.draw(true)
  sigLastX = p.x; sigLastY = p.y; sigHasInk.value = true
}
function onSigEnd() {}

async function submitSignature() {
  if (!sigCtx) return; submitting.value = true
  uni.canvasToTempFilePath({
    canvasId: 'sig-canvas', fileType: 'png',
    success: async (res) => { try { await uploadAttachment(res.tempFilePath, 'signature'); closeSignature() } finally { submitting.value = false } },
    fail: () => { submitting.value = false; uni.showToast({ title: '导出签名失败', icon: 'none' }) },
  })
}
</script>

<style lang="scss">
.page { padding: 24rpx; }
.loading { text-align: center; color: #909399; padding: 100rpx 0; font-size: 26rpx; }
.head {
  background: #001529; color: #fff; padding: 30rpx 24rpx;
  border-radius: 10rpx; margin-bottom: 16rpx;
}
.task-no { font-size: 36rpx; font-weight: 600; margin-bottom: 12rpx; }
.meta { display: flex; gap: 12rpx; align-items: center; flex-wrap: wrap; }
.meta .type { font-size: 24rpx; color: #8fb3e0; }
.tag { font-size: 22rpx; padding: 4rpx 14rpx; border-radius: 4rpx; font-weight: 500; }
.tag-warn { background: #fdf6ec; color: #e6a23c; }
.tag-primary { background: #ecf5ff; color: #409eff; }
.tag-success { background: #f0f9eb; color: #67c23a; }
.tag-info { background: #f4f4f5; color: #909399; }
.tag-danger { background: #fef0f0; color: #f56c6c; }
.prio { font-size: 20rpx; padding: 2rpx 10rpx; border-radius: 4rpx; }
.prio.urgent { background: #fef0f0; color: #f56c6c; }
.prio.critical { background: #f56c6c; color: #fff; }

.card {
  background: #fff; border-radius: 10rpx; padding: 24rpx; margin-bottom: 16rpx;
}
.card-title {
  font-size: 26rpx; font-weight: 600; color: #1f2d3d;
  margin-bottom: 14rpx; border-bottom: 1rpx solid #ebeef5; padding-bottom: 10rpx;
  display: flex; align-items: center; justify-content: space-between;
}
.expand-arrow { font-size: 22rpx; color: #909399; }
.row { display: flex; font-size: 26rpx; padding: 10rpx 0; }
.row .lbl { width: 170rpx; color: #909399; }
.row .val { flex: 1; color: #1f2d3d; }
.total-row { border-top: 1rpx solid #ebeef5; padding-top: 12rpx; margin-top: 4rpx; }
.bold { font-weight: 600; }

.fault { font-size: 28rpx; color: #1f2d3d; line-height: 1.6; }

.action-row { display: flex; flex-wrap: wrap; gap: 16rpx; }
.btn {
  flex: 1; min-width: 200rpx; height: 80rpx; font-size: 28rpx; border-radius: 8rpx; border: 0;
}
.btn.primary { background: #1890ff; color: #fff; }
.btn.ghost { background: #ecf5ff; color: #409eff; border: 1rpx solid #d9ecff; }

.cost-row { display: flex; justify-content: space-between; padding: 10rpx 0; font-size: 26rpx; }
.cost-row.total { border-top: 1rpx solid #ebeef5; margin-top: 6rpx; padding-top: 14rpx; font-weight: 600; font-size: 30rpx; }
.cost-lbl { color: #606266; }
.cost-val { color: #1f2d3d; font-feature-settings: 'tnum'; }
.empty-hint { text-align: center; color: #909399; font-size: 24rpx; padding: 20rpx 0; }

/* 成本明细展开 */
.detail-section { margin-top: 16rpx; padding-top: 12rpx; border-top: 1rpx dashed #ebeef5; }
.detail-title { font-size: 24rpx; font-weight: 600; color: #606266; margin-bottom: 8rpx; }
.detail-item { padding: 8rpx 0; }
.detail-main { font-size: 24rpx; color: #1f2d3d; }
.detail-sub { font-size: 22rpx; color: #909399; margin-top: 2rpx; }

/* 时间线 */
.timeline { padding-left: 8rpx; }
.tl-item { display: flex; gap: 16rpx; padding-bottom: 20rpx; position: relative; }
.tl-item:not(:last-child)::before {
  content: ''; position: absolute; left: 8rpx; top: 20rpx; bottom: 0;
  width: 2rpx; background: #e4e7ed;
}
.tl-dot { width: 16rpx; height: 16rpx; border-radius: 50%; background: #c0c4cc; flex-shrink: 0; margin-top: 6rpx; }
.tl-item.active .tl-dot { background: #1890ff; }
.tl-content { flex: 1; min-width: 0; }
.tl-head { display: flex; justify-content: space-between; align-items: center; }
.tl-type { font-size: 26rpx; font-weight: 500; color: #1f2d3d; }
.tl-time { font-size: 22rpx; color: #909399; }
.tl-gps { font-size: 22rpx; color: #909399; margin-top: 4rpx; }
.tl-note { font-size: 24rpx; color: #606266; margin-top: 4rpx; }
.worklog-img { width: 200rpx; height: 200rpx; border-radius: 8rpx; margin-top: 8rpx; }
.worklog-thumb { width: 120rpx; height: 120rpx; border-radius: 6rpx; }

/* AI 建议 */
.ai-suggestions { background: #f0f9eb; border-radius: 8rpx; padding: 16rpx; margin: 8rpx 0; }
.ai-title { font-size: 24rpx; font-weight: 600; color: #67c23a; }
.ai-item { font-size: 24rpx; color: #1f2d3d; padding: 8rpx 0; border-bottom: 1rpx solid #e1f3d8; }
.ai-item:last-child { border-bottom: 0; }

/* 评分 */
.rating-row { display: flex; gap: 8rpx; }
.star { font-size: 40rpx; color: #c0c4cc; }
.star.active { color: #f5a623; }

/* 弹窗 */
.modal-mask {
  position: fixed; left: 0; right: 0; top: 0; bottom: 0;
  background: rgba(0, 0, 0, 0.5); z-index: 999; display: flex; align-items: flex-end;
}
.modal-sheet {
  width: 100%; background: #fff; border-radius: 24rpx 24rpx 0 0;
  padding: 28rpx 32rpx 40rpx; max-height: 80vh; overflow: auto;
}
.modal-title {
  font-size: 32rpx; font-weight: 600; color: #1f2d3d; text-align: center;
  padding-bottom: 20rpx; border-bottom: 1rpx solid #ebeef5; margin-bottom: 20rpx;
}
.form-row { display: flex; align-items: center; padding: 16rpx 0; border-bottom: 1rpx solid #f5f7fa; }
.form-label { width: 150rpx; font-size: 26rpx; color: #606266; }
.form-input {
  flex: 1; height: 64rpx; padding: 0 16rpx; font-size: 28rpx;
  background: #f5f7fa; border: 1rpx solid #ebeef5; border-radius: 6rpx; box-sizing: border-box;
}
.form-textarea {
  width: 100%; min-height: 120rpx; padding: 16rpx; font-size: 28rpx;
  background: #f5f7fa; border: 1rpx solid #ebeef5; border-radius: 6rpx; box-sizing: border-box;
  margin-top: 8rpx;
}
.picker-trigger {
  flex: 1; height: 64rpx; padding: 0 16rpx; font-size: 28rpx; line-height: 64rpx;
  background: #f5f7fa; border: 1rpx solid #ebeef5; border-radius: 6rpx; box-sizing: border-box; color: #1f2d3d;
}
.radio-lbl { margin-right: 24rpx; font-size: 26rpx; }
.modal-hint { font-size: 22rpx; color: #909399; padding: 12rpx 0; }
.modal-actions { display: flex; gap: 16rpx; margin-top: 16rpx; }
.modal-actions .btn { flex: 1; height: 72rpx; font-size: 28rpx; }

/* 附件 */
.thumb-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12rpx; }
.thumb { width: 100%; height: 200rpx; border-radius: 8rpx; background: #f5f7fa; }

/* 签字 */
.sign-sheet { max-height: 90vh; }
.sign-tip { font-size: 24rpx; color: #909399; text-align: center; padding-bottom: 12rpx; }
.sign-canvas {
  width: 100%; height: 500rpx; background: #fafafa;
  border: 1rpx dashed #c0c4cc; border-radius: 8rpx; margin-bottom: 16rpx;
}
</style>
