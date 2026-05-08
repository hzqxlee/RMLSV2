<template>
  <div v-loading="loading">
    <h2>采购申请 <el-tag type="info" size="small">工程师起单 → 后勤审核 → 老板审批 → 采购 → 入库</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="4"><el-card><div class="kpi-label">待审核</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ stats.pendingReview ?? reviewCount }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">待老板审批</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ stats.pendingApproval ?? approveCount }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">采购中/到货</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ purchasingStageCount || purchasingCount }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">实际成本</div><div class="kpi-value">¥ {{ money(stats.totalActual ?? totalAmountLabel) }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">已付款</div><div class="kpi-value" style="color:var(--rms-c-success)">¥ {{ money(stats.paidAmount) }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="kpi-label">未付款</div><div class="kpi-value" style="color:var(--rms-c-danger)">¥ {{ money(stats.unpaidAmount) }}</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <el-select v-model="filterStatus" placeholder="全部状态" clearable size="small" @change="load" style="width:180px">
          <el-option value="PENDING_REVIEW" label="待审核" />
          <el-option value="PENDING_APPROVAL" label="待审批" />
          <el-option value="APPROVED" label="已批准" />
          <el-option value="PURCHASING" label="采购中" />
          <el-option value="ARRIVED" label="已到货" />
          <el-option value="STOCKED" label="已入库" />
          <el-option value="REJECTED" label="已拒绝" />
        </el-select>
        <div class="spacer"></div>
        <el-button type="primary" size="small" @click="showNew = true">新建采购申请</el-button>
      </div>
      <el-table :data="list" size="small" @row-click="open">
        <el-table-column type="expand">
          <template #default="{row}">
            <div style="padding: 10px 30px; background:var(--rms-c-bg)">
              <div style="font-weight:600; margin-bottom:8px">商品明细</div>
              <el-table :data="detailMap[row.id]?.items || []" size="small" style="margin-bottom:12px">
                <el-table-column prop="sortNo" label="#" width="50" align="center" />
                <el-table-column prop="name" label="名称" />
                <el-table-column prop="qty" label="数量" width="70" align="center" />
                <el-table-column label="平台" width="90">
                  <template #default="{row: it}">
                    <el-tag size="small" :type="it.sourcePlatform === 'TAOBAO' ? 'warning' : (it.sourcePlatform === 'XIANYU' ? '' : 'success')">{{ platformLabel(it.sourcePlatform) }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="sellerName" label="卖家" />
                <el-table-column label="评分" width="70">
                  <template #default="{row: it}">★ {{ it.sellerRating || '—' }}</template>
                </el-table-column>
                <el-table-column label="单价" width="100" align="right">
                  <template #default="{row: it}">¥ {{ it.estUnitPrice }}</template>
                </el-table-column>
                <el-table-column label="实付" width="100" align="right">
                  <template #default="{row: it}">¥ {{ money(it.actualUnitPrice ?? it.estUnitPrice) }}</template>
                </el-table-column>
                <el-table-column label="到货" width="90" align="center">
                  <template #default="{row: it}">{{ it.receivedQty ?? 0 }} / {{ it.qty }}</template>
                </el-table-column>
                <el-table-column label="链接" width="80">
                  <template #default="{row: it}">
                    <el-link v-if="it.sourceUrl" type="primary" :href="it.sourceUrl" target="_blank">查看 →</el-link>
                  </template>
                </el-table-column>
              </el-table>
              <div style="font-weight:600; margin-bottom:6px">审批流</div>
              <div style="display:flex; gap:16px; flex-wrap:wrap">
                <div v-for="(a, i) in detailMap[row.id]?.approvals || []" :key="i" class="flow-node">
                  <el-tag size="small" :type="a.action === 'APPROVE' ? 'success' : (a.action === 'REJECT' ? 'danger' : '')">{{ roleLabel(a.actorRole) }} · {{ actionLabel(a.action) }}</el-tag>
                  <div style="font-size:11px; color:var(--rms-c-text-weak); margin-top:2px">{{ a.actorName }}</div>
                  <div style="font-size:11px; color:var(--rms-c-text-placeholder)">{{ fmt(a.actedAt) }}</div>
                </div>
              </div>
              <!-- 物流信息（全员可见） -->
              <template v-if="row.status === 'PURCHASING' || row.status === 'ARRIVED' || row.status === 'STOCKED' || row.trackingNo">
                <div style="font-weight:600; margin:12px 0 6px">物流信息</div>
                <div v-if="row.trackingNo" class="logistics-box">
                  <el-tag size="small" type="warning">{{ courierLabel(row.courierCompany) }}</el-tag>
                  <span class="tracking-no">{{ row.trackingNo }}</span>
                  <el-button size="small" link type="primary" :loading="progressLoading[row.id]" @click.stop="loadProgress(row)">
                    <el-icon><Refresh /></el-icon>{{ progressMap[row.id] ? '刷新进度' : '查询进度' }}
                  </el-button>
                  <el-link type="info" :href="trackingUrl(row)" target="_blank" style="margin-left:8px; font-size:12px">快递 100 网页 ↗</el-link>
                  <span style="margin-left:auto; font-size:11px; color:var(--rms-c-text-weak)">{{ fmt(row.shippedAt) }}</span>
                </div>
                <div v-else style="font-size:12px; color:var(--rms-c-text-weak)">尚未录入快递单号</div>
                <div v-if="progressMap[row.id]" class="progress-box">
                  <div class="progress-head">
                    <el-tag size="small" :type="stateTag(progressMap[row.id].state)">{{ stateLabel(progressMap[row.id].state) }}</el-tag>
                    <span style="margin-left:8px; font-size:12px; color:var(--rms-c-text-weak)">共 {{ progressMap[row.id].data.length }} 条轨迹</span>
                  </div>
                  <el-timeline v-if="progressMap[row.id].data.length" style="margin-top:10px">
                    <el-timeline-item v-for="(n, i) in progressMap[row.id].data" :key="i" :timestamp="n.time || n.ftime" :type="i === 0 ? 'primary' : ''" :hollow="i !== 0" size="small" placement="top">
                      {{ n.context }}
                    </el-timeline-item>
                  </el-timeline>
                  <el-empty v-else description="暂无轨迹" :image-size="40" />
                </div>
              </template>
              <div v-if="['PURCHASING','ARRIVED','STOCKED'].includes(row.status)" style="font-weight:600; margin:12px 0 6px">费用闭环</div>
              <div v-if="['PURCHASING','ARRIVED','STOCKED'].includes(row.status)" class="closure-box">
                <div>
                  <span class="closure-label">实际成本</span>
                  <b>¥ {{ money(row.totalActual ?? row.totalEstimated) }}</b>
                  <span v-if="row.arrivedAt" class="closure-time">到货 {{ fmt(row.arrivedAt) }}</span>
                </div>
                <div>
                  <span class="closure-label">付款</span>
                  <b :style="{color: row.paidAmount ? 'var(--rms-c-success)' : 'var(--rms-c-text-weak)'}">¥ {{ money(row.paidAmount) }}</b>
                  <span v-if="row.paidAt" class="closure-time">{{ paymentMethodLabel(row.paymentMethod) }} · {{ fmt(row.paidAt) }}</span>
                </div>
                <div>
                  <span class="closure-label">发票</span>
                  <b :style="{color: row.invoiceNo ? 'var(--rms-c-success)' : 'var(--rms-c-text-weak)'}">{{ row.invoiceNo || '未登记' }}</b>
                  <span v-if="row.invoiceAmount" class="closure-time">¥ {{ money(row.invoiceAmount) }}</span>
                </div>
              </div>
              <div style="margin-top:12px; text-align:right">
                <el-button v-if="isStaff && row.status === 'PENDING_REVIEW'" type="primary" size="small" @click.stop="action(row.id, 'review')">审核通过</el-button>
                <el-button v-if="isStaff && row.status === 'PENDING_REVIEW'" type="danger" size="small" @click.stop="action(row.id, 'reject')">拒绝</el-button>
                <el-button v-if="isBoss && row.status === 'PENDING_APPROVAL'" type="success" size="small" @click.stop="action(row.id, 'approve')">批准</el-button>
                <el-button v-if="isBoss && row.status === 'PENDING_APPROVAL'" type="danger" size="small" @click.stop="action(row.id, 'reject')">拒绝</el-button>
                <el-button v-if="canManage && row.status === 'APPROVED'" type="primary" size="small" @click.stop="action(row.id, 'start-purchase')">开始采购</el-button>
                <el-button v-if="canManage && row.status === 'PURCHASING'" type="warning" size="small" @click.stop="openTracking(row)">{{ row.trackingNo ? '修改快递单号' : '录入快递单号' }}</el-button>
                <el-button v-if="canManage && ['PURCHASING','ARRIVED','STOCKED'].includes(row.status)" size="small" @click.stop="openPayment(row)">登记付款</el-button>
                <el-button v-if="canManage && ['PURCHASING','ARRIVED','STOCKED'].includes(row.status)" size="small" @click.stop="openInvoice(row)">登记发票</el-button>
                <el-button v-if="canManage && row.status === 'PURCHASING'" type="success" size="small" @click.stop="openArrival(row)">确认到货</el-button>
                <el-button v-if="canManage && ['PURCHASING','ARRIVED'].includes(row.status)" type="success" size="small" @click.stop="action(row.id, 'stock')">登记入库</el-button>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="requestNo" label="申请号" width="140" />
        <el-table-column prop="applicantName" label="申请人" width="90" />
        <el-table-column label="优先级" width="80">
          <template #default="{row}"><el-tag size="small" :type="row.priority === 'URGENT' ? 'danger' : ''">{{ row.priority === 'URGENT' ? '紧急' : '普通' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="reason" label="采购原因" show-overflow-tooltip />
        <el-table-column label="金额" width="120" align="right">
          <template #default="{row}">¥ {{ Number(row.totalEstimated).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template #default="{row}"><el-tag size="small" :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag></template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="showNew" title="新建采购申请（粘贴电商链接）" width="820px">
      <el-alert type="info" :closable="false" style="margin-bottom:10px">
        粘贴淘宝 / 咸鱼 / 京东等链接，系统会识别平台、商品标题、价格等可用信息；解析不到的字段可手动补齐。
      </el-alert>
      <el-form label-width="80px">
        <el-form-item label="采购原因"><el-input v-model="form.reason" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="紧急度"><el-radio-group v-model="form.priority"><el-radio label="NORMAL">普通</el-radio><el-radio label="URGENT">紧急</el-radio></el-radio-group></el-form-item>
      </el-form>
      <div class="parse-box">
        <el-input v-model="parseUrl" placeholder="粘贴商品链接后解析并加入明细" clearable>
          <template #append>
            <el-button :loading="parseLoading" @click="parseLink">解析并添加</el-button>
          </template>
        </el-input>
      </div>
      <h4>商品清单 <el-button size="small" @click="addItem" style="margin-left:8px">+ 手动添加</el-button></h4>
      <div v-for="(it, idx) in form.items" :key="idx" class="item-row">
        <el-row :gutter="8">
          <el-col :span="5"><el-input v-model="it.name" placeholder="名称" size="small" /></el-col>
          <el-col :span="4"><el-input v-model="it.spec" placeholder="规格/商品ID" size="small" /></el-col>
          <el-col :span="3"><el-input-number v-model="it.qty" :min="1" size="small" style="width:100%" /></el-col>
          <el-col :span="4"><el-input v-model="it.estUnitPrice" placeholder="单价" size="small" /></el-col>
          <el-col :span="3">
            <el-select v-model="it.sourcePlatform" size="small" placeholder="平台">
              <el-option value="TAOBAO" label="淘宝" /><el-option value="XIANYU" label="咸鱼" /><el-option value="JD" label="京东" />
              <el-option value="PDD" label="拼多多" /><el-option value="ALI1688" label="1688" /><el-option value="OFFLINE" label="线下" />
            </el-select>
          </el-col>
          <el-col :span="4"><el-input v-model="it.sourceUrl" placeholder="链接 (可选)" size="small" /></el-col>
          <el-col :span="1"><el-button size="small" @click="form.items.splice(idx,1)" text>×</el-button></el-col>
        </el-row>
        <div v-if="it.sourceTitle || it.sellerName" class="source-hint">
          <span v-if="it.sourceTitle">标题：{{ it.sourceTitle }}</span>
          <span v-if="it.sellerName">卖家：{{ it.sellerName }}</span>
        </div>
      </div>
      <template #footer>
        <el-button @click="showNew = false">取消</el-button>
        <el-button type="primary" @click="submit">提交</el-button>
      </template>
    </el-dialog>

    <!-- 录入快递单号 -->
    <el-dialog v-model="trackingVisible" :title="`录入快递单号 · ${trackingTarget?.requestNo || ''}`" width="480px">
      <el-form label-width="110px">
        <el-form-item label="承运商" required>
          <el-select v-model="trackingForm.courierCompany" style="width:100%" placeholder="请选择">
            <el-option v-for="c in COURIERS" :key="c.code" :value="c.code" :label="c.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="快递单号" required>
          <el-input v-model="trackingForm.trackingNo" placeholder="粘贴或扫描快递单号" />
        </el-form-item>
        <el-form-item label="收件人手机">
          <el-input v-model="trackingForm.receiverPhone" placeholder="尾号 4 位即可，如 1234" maxlength="11" />
          <div style="font-size:12px; color:var(--rms-c-text-weak); margin-top:4px">
            顺丰必填（脱敏校验用）；其他快递可留空，但填了查件更稳定。
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="trackingVisible = false">取消</el-button>
        <el-button type="primary" :loading="trackingSubmitting" @click="submitTracking">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="arrivalVisible" :title="`确认到货 · ${arrivalTarget?.requestNo || ''}`" width="760px">
      <el-table :data="arrivalItems" size="small">
        <el-table-column prop="name" label="名称" min-width="180" />
        <el-table-column prop="qty" label="申请数量" width="90" align="center" />
        <el-table-column label="到货数量" width="140">
          <template #default="{row}">
            <el-input-number v-model="row.receivedQty" :min="0" :precision="2" :step="1" size="small" style="width:120px" />
          </template>
        </el-table-column>
        <el-table-column label="实付单价" width="150">
          <template #default="{row}">
            <el-input-number v-model="row.actualUnitPrice" :min="0" :precision="2" :step="10" size="small" style="width:130px" />
          </template>
        </el-table-column>
        <el-table-column label="小计" width="110" align="right">
          <template #default="{row}">¥ {{ money(Number(row.receivedQty || 0) * Number(row.actualUnitPrice || 0)) }}</template>
        </el-table-column>
      </el-table>
      <el-input v-model="arrivalRemark" type="textarea" :rows="2" placeholder="到货备注，如缺货、换货、包装异常" style="margin-top:10px" />
      <template #footer>
        <el-button @click="arrivalVisible = false">取消</el-button>
        <el-button type="primary" :loading="arrivalSubmitting" @click="submitArrival">确认到货</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="paymentVisible" :title="`登记付款 · ${paymentTarget?.requestNo || ''}`" width="480px">
      <el-form label-width="90px">
        <el-form-item label="付款金额" required>
          <el-input-number v-model="paymentForm.paidAmount" :min="0" :precision="2" :step="100" :controls="false" style="width:100%" />
        </el-form-item>
        <el-form-item label="付款方式">
          <el-select v-model="paymentForm.paymentMethod" style="width:100%">
            <el-option value="BANK_TRANSFER" label="银行转账" />
            <el-option value="ALIPAY" label="支付宝" />
            <el-option value="WECHAT" label="微信" />
            <el-option value="CASH" label="现金" />
            <el-option value="OTHER" label="其他" />
          </el-select>
        </el-form-item>
        <el-form-item label="流水号">
          <el-input v-model="paymentForm.paymentNo" placeholder="选填" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="paymentForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="paymentVisible = false">取消</el-button>
        <el-button type="primary" :loading="paymentSubmitting" @click="submitPayment">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="invoiceVisible" :title="`登记发票 · ${invoiceTarget?.requestNo || ''}`" width="480px">
      <el-form label-width="90px">
        <el-form-item label="发票号码" required>
          <el-input v-model="invoiceForm.invoiceNo" />
        </el-form-item>
        <el-form-item label="发票金额">
          <el-input-number v-model="invoiceForm.invoiceAmount" :min="0" :precision="2" :step="100" :controls="false" style="width:100%" />
        </el-form-item>
        <el-form-item label="附件链接">
          <el-input v-model="invoiceForm.invoiceFileUrl" placeholder="选填，发票文件或图片 URL" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="invoiceVisible = false">取消</el-button>
        <el-button type="primary" :loading="invoiceSubmitting" @click="submitInvoice">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted, reactive } from 'vue'
import http from '../api/http'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '../stores/auth'
import { purchaseStatusLabel, purchaseStatusType, roleLabel as roleLabelFn } from '../constants/status'
const auth = useAuthStore()
const hasRole = r => (auth.user?.roles || []).includes(r)
const isBoss = computed(() => hasRole('BOSS'))
const isStaff = computed(() => hasRole('STAFF'))
const canManage = computed(() => hasRole('BOSS') || hasRole('STAFF'))
const list = ref([]); const loading = ref(false); const filterStatus = ref('')
const stats = ref({})
const detailMap = ref({})
const showNew = ref(false)
const parseUrl = ref('')
const parseLoading = ref(false)
const newItem = () => ({ name: '', spec: '', qty: 1, unit: '个', estUnitPrice: '', sourcePlatform: 'TAOBAO', sourceUrl: '', sourceTitle: '', sourcePrice: null, sellerName: '' })
const form = reactive({ reason: '', priority: 'NORMAL', items: [newItem()] })
const reviewCount = computed(() => list.value.filter(x => x.status === 'PENDING_REVIEW').length)
const approveCount = computed(() => list.value.filter(x => x.status === 'PENDING_APPROVAL').length)
const purchasingCount = computed(() => list.value.filter(x => x.status === 'PURCHASING' || x.status === 'APPROVED').length)
const purchasingStageCount = computed(() => Number(stats.value.approved || 0) + Number(stats.value.purchasing || 0) + Number(stats.value.arrived || 0))
const totalAmountLabel = computed(() => list.value.reduce((s, x) => s + Number(x.totalEstimated || 0), 0).toFixed(2))
const statusLabel = purchaseStatusLabel
const statusType = purchaseStatusType
const platformLabel = p => ({ TAOBAO: '淘宝', XIANYU: '咸鱼', JD: '京东', PDD: '拼多多', ALI1688: '1688', OFFLINE: '线下' }[p] || '—')
const roleLabel = roleLabelFn
const actionLabel = a => ({ SUBMIT: '提交', REVIEW: '审核', APPROVE: '批准', REJECT: '拒绝', PURCHASE: '采购', SHIP: '发货', ARRIVE: '到货', PAYMENT: '付款', INVOICE: '发票', STOCK: '入库' }[a] || a)
const paymentMethodLabel = m => ({ BANK_TRANSFER: '银行转账', ALIPAY: '支付宝', WECHAT: '微信', CASH: '现金', OTHER: '其他' }[m] || m || '—')
const fmt = iso => iso ? new Date(iso).toLocaleString('zh-CN') : ''
const money = v => Number(v || 0).toFixed(2)
const load = async () => {
  loading.value = true
  try {
    const [d, s] = await Promise.all([
      http.get('/purchase-requests', { params: { status: filterStatus.value, size: 50 } }),
      canManage.value ? http.get('/purchase-requests/stats') : Promise.resolve({}),
    ])
    list.value = d.list
    stats.value = s || {}
  } finally { loading.value = false }
}
const open = async (row) => {
  if (!detailMap.value[row.id]) detailMap.value[row.id] = await http.get(`/purchase-requests/${row.id}`)
}
const ensureDetail = async (row) => {
  if (!detailMap.value[row.id]) detailMap.value[row.id] = await http.get(`/purchase-requests/${row.id}`)
  return detailMap.value[row.id]
}
const action = async (id, name) => {
  let payload = { comment: '操作确认', reason: '拒绝' }
  if (name === 'reject') {
    let value = ''
    try {
      const result = await ElMessageBox.prompt('请输入拒绝原因', '拒绝采购申请', {
        inputType: 'textarea',
        confirmButtonText: '确认拒绝',
        cancelButtonText: '取消',
        type: 'warning',
      })
      value = result.value || ''
    } catch (_) { return }
    payload = { comment: value || '', reason: value || '' }
  }
  await http.post(`/purchase-requests/${id}/${name}`, payload)
  ElMessage.success('已操作')
  delete detailMap.value[id]
  load()
}
// ── 物流进度查询（代调快递100）───────────────────────
const progressMap = reactive({})  // { [requestId]: { nu, state, data: [...] } }
const progressLoading = reactive({})
const stateLabel = s => ({ '0': '在途中', '1': '已揽收', '2': '疑难', '3': '已签收', '4': '退签', '5': '同城派送中', '6': '退回', '7': '转单', '14': '拒签' }[s] || '处理中')
const stateTag = s => ({ '0': 'primary', '1': 'primary', '3': 'success', '4': 'warning', '6': 'warning', '14': 'danger', '2': 'danger' }[s] || '')
const loadProgress = async (row) => {
  progressLoading[row.id] = true
  try {
    const r = await http.get(`/purchase-requests/${row.id}/progress`)
    progressMap[row.id] = r
  } finally { progressLoading[row.id] = false }
}

// ── 快递单号录入 ──────────────────────────────────────
const COURIERS = [
  { code: 'shunfeng',   name: '顺丰速运' },
  { code: 'zhongtong',  name: '中通快递' },
  { code: 'yuantong',   name: '圆通速递' },
  { code: 'shentong',   name: '申通快递' },
  { code: 'yunda',      name: '韵达速递' },
  { code: 'jd',         name: '京东物流' },
  { code: 'ems',        name: 'EMS' },
  { code: 'huitongkuaidi', name: '百世汇通' },
  { code: 'debangwuliu', name: '德邦物流' },
  { code: 'other',      name: '其他' },
]
const courierLabel = c => (COURIERS.find(x => x.code === c) || {}).name || c || '—'
const trackingUrl = row => `https://www.kuaidi100.com/chaxun?com=${row.courierCompany || ''}&nu=${row.trackingNo || ''}`
const trackingVisible = ref(false)
const trackingSubmitting = ref(false)
const trackingTarget = ref(null)
const trackingForm = reactive({ courierCompany: '', trackingNo: '', receiverPhone: '' })
const openTracking = (row) => {
  trackingTarget.value = row
  trackingForm.courierCompany = row.courierCompany || ''
  trackingForm.trackingNo = row.trackingNo || ''
  trackingForm.receiverPhone = row.receiverPhone || ''
  trackingVisible.value = true
}
const submitTracking = async () => {
  if (!trackingForm.courierCompany) { ElMessage.warning('请选择承运商'); return }
  if (!trackingForm.trackingNo?.trim()) { ElMessage.warning('请填写快递单号'); return }
  if (trackingForm.courierCompany === 'shunfeng' && !trackingForm.receiverPhone?.trim()) {
    ElMessage.warning('顺丰单号必须填收件人手机尾号'); return
  }
  trackingSubmitting.value = true
  try {
    await http.post(`/purchase-requests/${trackingTarget.value.id}/tracking`, {
      courierCompany: trackingForm.courierCompany,
      trackingNo: trackingForm.trackingNo.trim(),
      receiverPhone: (trackingForm.receiverPhone || '').trim(),
    })
    ElMessage.success('已保存')
    trackingVisible.value = false
    await load()
  } finally { trackingSubmitting.value = false }
}

// ── 到货 / 付款 / 发票 ────────────────────────────────
const arrivalVisible = ref(false)
const arrivalSubmitting = ref(false)
const arrivalTarget = ref(null)
const arrivalItems = ref([])
const arrivalRemark = ref('')
const openArrival = async (row) => {
  const detail = await ensureDetail(row)
  arrivalTarget.value = row
  arrivalItems.value = (detail.items || []).map(it => ({
    id: it.id,
    name: it.name,
    qty: Number(it.qty || 0),
    receivedQty: Number(it.receivedQty ?? it.qty ?? 0),
    actualUnitPrice: Number(it.actualUnitPrice ?? it.estUnitPrice ?? 0),
  }))
  arrivalRemark.value = ''
  arrivalVisible.value = true
}
const submitArrival = async () => {
  const items = arrivalItems.value.map(it => ({ itemId: it.id, receivedQty: it.receivedQty, actualUnitPrice: it.actualUnitPrice }))
  if (!items.some(it => Number(it.receivedQty || 0) > 0)) { ElMessage.warning('至少需要一条到货数量大于 0'); return }
  arrivalSubmitting.value = true
  try {
    await http.post(`/purchase-requests/${arrivalTarget.value.id}/arrival`, { items, remark: arrivalRemark.value })
    ElMessage.success('已确认到货')
    arrivalVisible.value = false
    delete detailMap.value[arrivalTarget.value.id]
    await load()
  } finally { arrivalSubmitting.value = false }
}

const paymentVisible = ref(false)
const paymentSubmitting = ref(false)
const paymentTarget = ref(null)
const paymentForm = reactive({ paidAmount: 0, paymentMethod: 'BANK_TRANSFER', paymentNo: '', remark: '' })
const openPayment = (row) => {
  paymentTarget.value = row
  paymentForm.paidAmount = Number(row.paidAmount ?? row.totalActual ?? row.totalEstimated ?? 0)
  paymentForm.paymentMethod = row.paymentMethod || 'BANK_TRANSFER'
  paymentForm.paymentNo = row.paymentNo || ''
  paymentForm.remark = row.paymentRemark || ''
  paymentVisible.value = true
}
const submitPayment = async () => {
  if (Number(paymentForm.paidAmount || 0) <= 0) { ElMessage.warning('付款金额必须大于 0'); return }
  paymentSubmitting.value = true
  try {
    await http.post(`/purchase-requests/${paymentTarget.value.id}/payment`, { ...paymentForm })
    ElMessage.success('已登记付款')
    paymentVisible.value = false
    delete detailMap.value[paymentTarget.value.id]
    await load()
  } finally { paymentSubmitting.value = false }
}

const invoiceVisible = ref(false)
const invoiceSubmitting = ref(false)
const invoiceTarget = ref(null)
const invoiceForm = reactive({ invoiceNo: '', invoiceAmount: 0, invoiceFileUrl: '' })
const openInvoice = (row) => {
  invoiceTarget.value = row
  invoiceForm.invoiceNo = row.invoiceNo || ''
  invoiceForm.invoiceAmount = Number(row.invoiceAmount ?? row.totalActual ?? row.paidAmount ?? row.totalEstimated ?? 0)
  invoiceForm.invoiceFileUrl = row.invoiceFileUrl || ''
  invoiceVisible.value = true
}
const submitInvoice = async () => {
  if (!invoiceForm.invoiceNo?.trim()) { ElMessage.warning('请填写发票号码'); return }
  invoiceSubmitting.value = true
  try {
    await http.post(`/purchase-requests/${invoiceTarget.value.id}/invoice`, { ...invoiceForm, invoiceNo: invoiceForm.invoiceNo.trim() })
    ElMessage.success('已登记发票')
    invoiceVisible.value = false
    delete detailMap.value[invoiceTarget.value.id]
    await load()
  } finally { invoiceSubmitting.value = false }
}

const addItem = () => form.items.push(newItem())
const emptyItem = it => !it.name?.trim() && !it.sourceUrl?.trim() && !it.estUnitPrice
const parseLink = async () => {
  if (!parseUrl.value?.trim()) { ElMessage.warning('请先粘贴商品链接'); return }
  parseLoading.value = true
  try {
    const parsed = await http.post('/purchase-requests/parse-link', { url: parseUrl.value.trim() })
    const item = {
      ...newItem(),
      ...parsed,
      estUnitPrice: parsed.estUnitPrice ?? parsed.sourcePrice ?? '',
      sourcePrice: parsed.sourcePrice ?? parsed.estUnitPrice ?? null,
    }
    const firstEmpty = form.items.findIndex(emptyItem)
    if (firstEmpty >= 0) form.items.splice(firstEmpty, 1, item)
    else form.items.push(item)
    if (!form.reason && item.name) form.reason = `采购 ${item.name}`
    parseUrl.value = ''
    ElMessage.success(parsed.hint || '已解析并加入明细')
  } finally { parseLoading.value = false }
}
const submit = async () => {
  const items = form.items.filter(it => it.name?.trim())
  if (!form.reason?.trim()) { ElMessage.warning('请填写采购原因'); return }
  if (items.length === 0) { ElMessage.warning('至少填写一条商品明细'); return }
  await http.post('/purchase-requests', { ...form, reason: form.reason.trim(), items })
  ElMessage.success('已提交采购申请')
  showNew.value = false
  form.reason = ''; form.items = [newItem()]
  load()
}
onMounted(load)
</script>
<style>
.flow-node { background: var(--rms-c-bg-card); padding: 8px 12px; border-radius: 4px; text-align: center; min-width: 110px; box-shadow: 0 1px 2px rgba(0,0,0,0.05); }
.parse-box { margin: 10px 0 12px; }
.item-row { padding: 8px 0; border-bottom: 1px dashed var(--rms-c-border); }
.source-hint { display: flex; gap: 12px; margin: 6px 0 0; font-size: 12px; color: var(--rms-c-text-weak); }
.logistics-box { display: flex; align-items: center; gap: 8px; padding: 8px 10px; background: var(--rms-c-bg-orange); border: 1px solid var(--rms-c-border); border-radius: 4px; font-size: 13px; }
.logistics-box .tracking-no { font-family: Menlo, Consolas, monospace; font-weight: 500; color: var(--rms-c-text); letter-spacing: 0.5px; }
.progress-box { margin-top: 10px; padding: 10px 12px; background: var(--rms-c-bg-blue); border: 1px solid var(--rms-c-border); border-radius: 4px; }
.progress-box .progress-head { display: flex; align-items: center; }
.closure-box { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; padding: 10px 12px; background: var(--rms-c-bg-card); border: 1px solid var(--rms-c-border); border-radius: 4px; }
.closure-box > div { min-width: 0; }
.closure-label { display: block; color: var(--rms-c-text-weak); font-size: 12px; margin-bottom: 4px; }
.closure-time { display: block; color: var(--rms-c-text-placeholder); font-size: 11px; margin-top: 4px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
</style>
