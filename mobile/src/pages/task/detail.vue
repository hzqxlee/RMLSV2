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

      <!-- 状态推进 -->
      <view class="card">
        <view class="card-title">操作</view>
        <view class="action-row">
          <button
            v-if="task.status === 'NEW' && auth.isBoss"
            class="btn primary"
            @click="dispatch"
          >派给我</button>

          <button
            v-if="canAdvance"
            class="btn primary"
            @click="advance"
          >推进到 {{ taskStatusLabel(nextStatus) }}</button>

          <button
            v-if="canAdvance"
            class="btn ghost"
            @click="openTimesheet('START_WORK')"
          >开始计时</button>

          <button
            v-if="isRepairing"
            class="btn ghost"
            @click="openTimesheet('LEAVE')"
          >停止计时</button>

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
          >📷 拍照</button>

          <button
            v-if="canRegisterCost"
            class="btn ghost"
            @click="openSignature"
          >✍️ 客户签字</button>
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

      <!-- 成本记录 -->
      <view class="card">
        <view class="card-title">成本记录</view>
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

const taskId = ref(null)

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
const attachments = ref([]) // [{url, category}]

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
    const [t, c] = await Promise.all([
      http.get('/tasks/' + taskId.value),
      http.get('/cost/task/' + taskId.value).catch(() => null),
    ])
    task.value = t
    cost.value = c || { summary: null, timesheet: [], expenses: [], partsUsage: [] }
    // 附件目前暂不通过接口查(后端无 listAttachments 端点),记在 session 内。
    // 用户拍照/签完会 push 到 attachments。重启页面会清空 — 后续迭代做持久化列表端点。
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
  DISPATCHED: 'ONSITE',
  ONSITE: 'DIAGNOSED',
  DIAGNOSED: 'REPAIRING',
  REPAIRING: 'DONE',
  DONE: 'VERIFIED',
  VERIFIED: 'CLOSED',
}[task.value?.status]))

const canAdvance = computed(() => !!nextStatus.value && !isTerminalFor(task.value?.status))
const isRepairing = computed(() => ['ONSITE', 'DIAGNOSED', 'REPAIRING'].includes(task.value?.status))
// 费用/配件登记:任务进入现场到完工之间都允许
const canRegisterCost = computed(() => ['ONSITE', 'DIAGNOSED', 'REPAIRING', 'DONE'].includes(task.value?.status))

function isTerminalFor(s) {
  return s === 'CLOSED' || s === 'CANCELLED'
}

function tagTypeOf(s) {
  return ({
    NEW: 'warn', DISPATCHED: 'warn',
    ONSITE: 'primary', DIAGNOSED: 'primary', REPAIRING: 'primary',
    DONE: 'success', VERIFIED: 'success', CLOSED: 'info',
    CANCELLED: 'danger',
  })[s] || ''
}

function sourceLabel(s) {
  return ({ CUSTOMER: '客户报修', QR: '扫码自助', PLAN: '计划生成', STAFF: '后勤录入', PROACTIVE: '工程师发现' })[s] || s || '—'
}

function fmtTime(iso) {
  if (!iso) return ''
  return String(iso).replace('T', ' ').substring(0, 16)
}
function fmtMoney(n) {
  return Number(n || 0).toFixed(2)
}

async function dispatch() {
  // 老板把任务派给自己(自己也是工程师)
  const engineerId = auth.user?.id
  if (!engineerId) {
    uni.showToast({ title: '无法识别当前用户', icon: 'none' })
    return
  }
  try {
    await http.post(`/tasks/${taskId.value}/dispatch`, { engineerId })
    uni.showToast({ title: '已接单', icon: 'success' })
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

async function openTimesheet(eventType) {
  try {
    await http.post(`/cost/task/${taskId.value}/timesheet`, {
      engineerId: auth.user?.id,
      eventType,
      source: 'MOBILE',
    })
    uni.showToast({ title: eventType === 'START_WORK' ? '已开始' : '已停止', icon: 'success' })
    await load()
  } catch (_) {}
}

// ---- 费用登记提交 ----
function closeExpenseDlg() {
  expenseDlg.value = false
  expenseForm.amount = ''
  expenseForm.remark = ''
  expenseTypeIdx.value = 0
}
async function submitExpense() {
  const amt = Number(expenseForm.amount)
  if (!amt || amt <= 0) {
    uni.showToast({ title: '请输入正确金额', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    await http.post(`/cost/task/${taskId.value}/expense`, {
      engineerId: auth.user?.id,
      engineerName: auth.displayName,
      expenseType: EXPENSE_TYPES[expenseTypeIdx.value].value,
      amount: amt,
      remark: expenseForm.remark || '',
    })
    uni.showToast({ title: '已提交', icon: 'success' })
    closeExpenseDlg()
    await load()
  } finally { submitting.value = false }
}

// ---- 配件登记 ----
async function openPartsDlg() {
  partsDlg.value = true
  if (partsOptions.value.length <= 1 || partsOptions.value[0].label === '加载中…') {
    try {
      const d = await http.get('/inventory/parts', { page: 1, size: 200 })
      const rows = d?.list || []
      if (rows.length === 0) {
        partsOptions.value = [{ label: '(仓库无配件)', value: 0 }]
      } else {
        partsOptions.value = rows.map(r => ({
          label: (r.parts?.name || r.parts?.partsNo || ('#' + r.parts?.id)) + (r.qty != null ? ` · 库存 ${r.qty}` : ''),
          value: r.parts?.id,
        }))
      }
    } catch (_) {
      partsOptions.value = [{ label: '(加载失败)', value: 0 }]
    }
  }
}
function closePartsDlg() {
  partsDlg.value = false
  partsForm.qty = '1'
  partsForm.costOwner = 'CONTRACT'
  partsForm.remark = ''
  partsIdx.value = 0
}
async function submitPartsUsage() {
  const partId = partsOptions.value[partsIdx.value]?.value
  if (!partId) {
    uni.showToast({ title: '请选择配件', icon: 'none' })
    return
  }
  const qty = Number(partsForm.qty)
  if (!qty || qty <= 0) {
    uni.showToast({ title: '请输入正确数量', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    await http.post(`/cost/task/${taskId.value}/parts-usage`, {
      partsId: partId,
      qty,
      costOwner: partsForm.costOwner,
      remark: partsForm.remark || '',
    })
    uni.showToast({ title: '已登记', icon: 'success' })
    closePartsDlg()
    await load()
  } finally { submitting.value = false }
}

function goProcurement() {
  const url = `/pages/procurement/create?taskId=${taskId.value}&taskNo=${task.value?.taskNo || ''}`
  uni.navigateTo({ url })
}

// ==== 拍照上传 ====
function capturePhoto() {
  uni.chooseImage({
    count: 3,
    sourceType: ['camera', 'album'],
    sizeType: ['compressed'],
    success: async (res) => {
      for (const filePath of res.tempFilePaths) {
        await uploadAttachment(filePath, 'photo')
      }
    },
    fail: (err) => {
      // 用户取消不弹 toast
      if (err.errMsg && !err.errMsg.includes('cancel')) {
        uni.showToast({ title: '无法打开相机', icon: 'none' })
      }
    },
  })
}

function uploadAttachment(filePath, category) {
  return new Promise((resolve) => {
    const token = uni.getStorageSync('rms.token')
    uni.showLoading({ title: '上传中…' })
    uni.uploadFile({
      url: getUploadUrl(),
      filePath,
      name: 'file',
      formData: { category },
      header: token ? { Authorization: 'Bearer ' + token } : {},
      success: (res) => {
        uni.hideLoading()
        try {
          const body = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
          if (body?.code === 0 && body?.data) {
            attachments.value.push({ url: resolveUrl(body.data), category })
            uni.showToast({ title: category === 'photo' ? '已上传' : '已保存', icon: 'success' })
          } else {
            uni.showToast({ title: body?.msg || '上传失败', icon: 'none' })
          }
        } catch (e) {
          uni.showToast({ title: '响应解析失败', icon: 'none' })
        }
        resolve()
      },
      fail: () => {
        uni.hideLoading()
        uni.showToast({ title: '上传失败', icon: 'none' })
        resolve()
      },
    })
  })
}

function getUploadUrl() {
  // 与 http.js 的 getBaseUrl 逻辑一致,但 uploadFile 要完整 URL
  // #ifdef APP-PLUS
  return `http://www.cmuzi.com:5173/api/tasks/${taskId.value}/attachments`
  // #endif
  // #ifdef H5
  return `/api/tasks/${taskId.value}/attachments`
  // #endif
}

function resolveUrl(relUrl) {
  // relUrl 形如 /files/tasks/{id}/xxx.jpg
  // 后端暴露的实际 URL 是 /api/tasks/{id}/files/{filename}
  if (!relUrl) return ''
  const m = relUrl.match(/\/files\/tasks\/(\d+)\/(.+)$/)
  if (m) return `/api/tasks/${m[1]}/files/${m[2]}`
  return relUrl
}

function previewAttachment(idx) {
  uni.previewImage({
    urls: attachments.value.map(a => a.url),
    current: attachments.value[idx].url,
  })
}

// ==== 客户签字 ====
function openSignature() {
  signDlg.value = true
  sigHasInk.value = false
  setTimeout(() => {
    // 延迟初始化 canvas,等 dialog 渲染完
    sigCtx = uni.createCanvasContext('sig-canvas')
    sigCtx.setStrokeStyle('#000')
    sigCtx.setLineWidth(3)
    sigCtx.setLineCap('round')
    sigCtx.setLineJoin('round')
    sigCtx.draw()
  }, 100)
}
function closeSignature() { signDlg.value = false }
function clearSignature() {
  if (sigCtx) { sigCtx.clearRect(0, 0, 2000, 2000); sigCtx.draw() }
  sigHasInk.value = false
}
function onSigStart(e) {
  const p = e.changedTouches?.[0] || e.touches?.[0]
  if (!p || !sigCtx) return
  sigLastX = p.x; sigLastY = p.y
}
function onSigMove(e) {
  const p = e.changedTouches?.[0] || e.touches?.[0]
  if (!p || !sigCtx) return
  sigCtx.beginPath()
  sigCtx.moveTo(sigLastX, sigLastY)
  sigCtx.lineTo(p.x, p.y)
  sigCtx.stroke()
  sigCtx.draw(true)
  sigLastX = p.x; sigLastY = p.y
  sigHasInk.value = true
}
function onSigEnd() { /* no-op */ }

async function submitSignature() {
  if (!sigCtx) return
  submitting.value = true
  uni.canvasToTempFilePath({
    canvasId: 'sig-canvas',
    fileType: 'png',
    success: async (res) => {
      try {
        await uploadAttachment(res.tempFilePath, 'signature')
        closeSignature()
      } finally { submitting.value = false }
    },
    fail: () => {
      submitting.value = false
      uni.showToast({ title: '导出签名失败', icon: 'none' })
    },
  })
}
</script>

<style lang="scss">
.page { padding: 24rpx; }
.loading { text-align: center; color: #909399; padding: 100rpx 0; font-size: 26rpx; }
.head {
  background: #001529;
  color: #fff;
  padding: 30rpx 24rpx;
  border-radius: 10rpx;
  margin-bottom: 16rpx;
}
.task-no { font-size: 36rpx; font-weight: 600; margin-bottom: 12rpx; }
.meta { display: flex; gap: 12rpx; align-items: center; flex-wrap: wrap; }
.meta .type { font-size: 24rpx; color: #8fb3e0; }
.tag {
  font-size: 22rpx;
  padding: 4rpx 14rpx;
  border-radius: 4rpx;
  font-weight: 500;
}
.tag-warn { background: #fdf6ec; color: #e6a23c; }
.tag-primary { background: #ecf5ff; color: #409eff; }
.tag-success { background: #f0f9eb; color: #67c23a; }
.tag-info { background: #f4f4f5; color: #909399; }
.tag-danger { background: #fef0f0; color: #f56c6c; }
.prio {
  font-size: 20rpx;
  padding: 2rpx 10rpx;
  border-radius: 4rpx;
}
.prio.urgent { background: #fef0f0; color: #f56c6c; }
.prio.critical { background: #f56c6c; color: #fff; }

.card {
  background: #fff;
  border-radius: 10rpx;
  padding: 24rpx;
  margin-bottom: 16rpx;
}
.card-title {
  font-size: 26rpx;
  font-weight: 600;
  color: #1f2d3d;
  margin-bottom: 14rpx;
  border-bottom: 1rpx solid #ebeef5;
  padding-bottom: 10rpx;
}
.row {
  display: flex;
  font-size: 26rpx;
  padding: 10rpx 0;
}
.row .lbl { width: 170rpx; color: #909399; }
.row .val { flex: 1; color: #1f2d3d; }

.fault {
  font-size: 28rpx;
  color: #1f2d3d;
  line-height: 1.6;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  gap: 16rpx;
}
.btn {
  flex: 1;
  min-width: 200rpx;
  height: 80rpx;
  font-size: 28rpx;
  border-radius: 8rpx;
  border: 0;
}
.btn.primary { background: #1890ff; color: #fff; }
.btn.ghost { background: #ecf5ff; color: #409eff; border: 1rpx solid #d9ecff; }

.cost-row {
  display: flex;
  justify-content: space-between;
  padding: 10rpx 0;
  font-size: 26rpx;
}
.cost-row.total {
  border-top: 1rpx solid #ebeef5;
  margin-top: 6rpx;
  padding-top: 14rpx;
  font-weight: 600;
  font-size: 30rpx;
}
.cost-lbl { color: #606266; }
.cost-val { color: #1f2d3d; font-feature-settings: 'tnum'; }
.empty-hint { text-align: center; color: #909399; font-size: 24rpx; padding: 20rpx 0; }

/* 弹窗 */
.modal-mask {
  position: fixed;
  left: 0; right: 0; top: 0; bottom: 0;
  background: rgba(0, 0, 0, 0.5);
  z-index: 999;
  display: flex;
  align-items: flex-end;
}
.modal-sheet {
  width: 100%;
  background: #fff;
  border-radius: 24rpx 24rpx 0 0;
  padding: 28rpx 32rpx 40rpx;
  max-height: 80vh;
  overflow: auto;
}
.modal-title {
  font-size: 32rpx;
  font-weight: 600;
  color: #1f2d3d;
  text-align: center;
  padding-bottom: 20rpx;
  border-bottom: 1rpx solid #ebeef5;
  margin-bottom: 20rpx;
}
.form-row {
  display: flex;
  align-items: center;
  padding: 16rpx 0;
  border-bottom: 1rpx solid #f5f7fa;
}
.form-label {
  width: 150rpx;
  font-size: 26rpx;
  color: #606266;
}
.form-input {
  flex: 1;
  height: 64rpx;
  padding: 0 16rpx;
  font-size: 28rpx;
  background: #f5f7fa;
  border: 1rpx solid #ebeef5;
  border-radius: 6rpx;
  box-sizing: border-box;
}
.picker-trigger {
  flex: 1;
  height: 64rpx;
  padding: 0 16rpx;
  font-size: 28rpx;
  line-height: 64rpx;
  background: #f5f7fa;
  border: 1rpx solid #ebeef5;
  border-radius: 6rpx;
  box-sizing: border-box;
  color: #1f2d3d;
}
.radio-lbl {
  margin-right: 24rpx;
  font-size: 26rpx;
}
.modal-hint {
  font-size: 22rpx;
  color: #909399;
  padding: 12rpx 0;
}
.modal-actions {
  display: flex;
  gap: 16rpx;
  margin-top: 16rpx;
}
.modal-actions .btn {
  flex: 1;
  height: 72rpx;
  font-size: 28rpx;
}

/* 附件缩略图 */
.thumb-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12rpx;
}
.thumb {
  width: 100%;
  height: 200rpx;
  border-radius: 8rpx;
  background: #f5f7fa;
}

/* 签字 */
.sign-sheet { max-height: 90vh; }
.sign-tip { font-size: 24rpx; color: #909399; text-align: center; padding-bottom: 12rpx; }
.sign-canvas {
  width: 100%;
  height: 500rpx;
  background: #fafafa;
  border: 1rpx dashed #c0c4cc;
  border-radius: 8rpx;
  margin-bottom: 16rpx;
}
</style>
