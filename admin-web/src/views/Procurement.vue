<template>
  <div v-loading="loading">
    <h2>采购申请 <el-tag type="info" size="small">工程师起单 → 后勤审核 → 老板审批 → 采购 → 入库</el-tag></h2>
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6"><el-card><div class="kpi-label">待审核</div><div class="kpi-value" style="color:var(--rms-c-warning)">{{ reviewCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">待老板审批</div><div class="kpi-value" style="color:var(--rms-c-danger)">{{ approveCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">采购中</div><div class="kpi-value" style="color:var(--rms-c-primary)">{{ purchasingCount }}</div></el-card></el-col>
      <el-col :span="6"><el-card><div class="kpi-label">申请金额合计</div><div class="kpi-value">¥ {{ totalAmountLabel }}</div></el-card></el-col>
    </el-row>
    <el-card>
      <div class="page-toolbar">
        <el-select v-model="filterStatus" placeholder="全部状态" clearable size="small" @change="load" style="width:180px">
          <el-option value="PENDING_REVIEW" label="待审核" />
          <el-option value="PENDING_APPROVAL" label="待审批" />
          <el-option value="APPROVED" label="已批准" />
          <el-option value="PURCHASING" label="采购中" />
          <el-option value="STOCKED" label="已入库" />
          <el-option value="REJECTED" label="已拒绝" />
        </el-select>
        <div class="spacer"></div>
        <el-button type="primary" size="small" @click="showNew = true">🤖 新建采购申请</el-button>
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
              <template v-if="row.status === 'PURCHASING' || row.status === 'STOCKED' || row.trackingNo">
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
              <div style="margin-top:12px; text-align:right">
                <el-button v-if="isBoss && row.status === 'PENDING_REVIEW'" type="primary" size="small" @click.stop="action(row.id, 'review')">审核通过</el-button>
                <el-button v-if="isBoss && row.status === 'PENDING_APPROVAL'" type="success" size="small" @click.stop="action(row.id, 'approve')">批准</el-button>
                <el-button v-if="isBoss && row.status === 'PENDING_APPROVAL'" type="danger" size="small" @click.stop="action(row.id, 'reject')">拒绝</el-button>
                <el-button v-if="canManage && row.status === 'APPROVED'" type="primary" size="small" @click.stop="action(row.id, 'start-purchase')">开始采购</el-button>
                <el-button v-if="canManage && row.status === 'PURCHASING'" type="warning" size="small" @click.stop="openTracking(row)">{{ row.trackingNo ? '修改快递单号' : '录入快递单号' }}</el-button>
                <el-button v-if="canManage && row.status === 'PURCHASING'" type="success" size="small" @click.stop="action(row.id, 'stock')">登记入库</el-button>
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

    <el-dialog v-model="showNew" title="🤖 新建采购申请（粘贴电商链接）" width="820px">
      <el-alert type="info" :closable="false" style="margin-bottom:10px">
        粘贴淘宝 / 咸鱼 / 京东链接。当前手动填写数据演示流程（未来 AI 会自动解析商品信息）。
      </el-alert>
      <el-form label-width="80px">
        <el-form-item label="采购原因"><el-input v-model="form.reason" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="紧急度"><el-radio-group v-model="form.priority"><el-radio label="NORMAL">普通</el-radio><el-radio label="URGENT">紧急</el-radio></el-radio-group></el-form-item>
      </el-form>
      <h4>商品清单 <el-button size="small" @click="addItem" style="margin-left:8px">+ 添加</el-button></h4>
      <div v-for="(it, idx) in form.items" :key="idx" class="item-row">
        <el-row :gutter="8">
          <el-col :span="6"><el-input v-model="it.name" placeholder="名称" size="small" /></el-col>
          <el-col :span="3"><el-input-number v-model="it.qty" :min="1" size="small" style="width:100%" /></el-col>
          <el-col :span="4"><el-input v-model="it.estUnitPrice" placeholder="单价" size="small" /></el-col>
          <el-col :span="3">
            <el-select v-model="it.sourcePlatform" size="small" placeholder="平台">
              <el-option value="TAOBAO" label="淘宝" /><el-option value="XIANYU" label="咸鱼" /><el-option value="JD" label="京东" />
            </el-select>
          </el-col>
          <el-col :span="7"><el-input v-model="it.sourceUrl" placeholder="链接 (可选)" size="small" /></el-col>
          <el-col :span="1"><el-button size="small" @click="form.items.splice(idx,1)" text>×</el-button></el-col>
        </el-row>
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
  </div>
</template>
<script setup>
import { ref, computed, onMounted, reactive } from 'vue'
import http from '../api/http'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'
import { purchaseStatusLabel, purchaseStatusType, roleLabel as roleLabelFn } from '../constants/status'
const auth = useAuthStore()
const hasRole = r => (auth.user?.roles || []).includes(r)
const isBoss = computed(() => hasRole('BOSS'))
const canManage = computed(() => hasRole('BOSS') || hasRole('STAFF'))
const list = ref([]); const loading = ref(false); const filterStatus = ref('')
const detailMap = ref({})
const showNew = ref(false)
const form = reactive({ reason: '', priority: 'NORMAL', items: [{ name: '', qty: 1, estUnitPrice: '', sourcePlatform: 'TAOBAO', sourceUrl: '' }] })
const reviewCount = computed(() => list.value.filter(x => x.status === 'PENDING_REVIEW').length)
const approveCount = computed(() => list.value.filter(x => x.status === 'PENDING_APPROVAL').length)
const purchasingCount = computed(() => list.value.filter(x => x.status === 'PURCHASING' || x.status === 'APPROVED').length)
const totalAmountLabel = computed(() => list.value.reduce((s, x) => s + Number(x.totalEstimated || 0), 0).toFixed(2))
const statusLabel = purchaseStatusLabel
const statusType = purchaseStatusType
const platformLabel = p => ({ TAOBAO: '淘宝', XIANYU: '咸鱼', JD: '京东', PDD: '拼多多', OFFLINE: '线下' }[p] || '—')
const roleLabel = roleLabelFn
const actionLabel = a => ({ SUBMIT: '提交', REVIEW: '审核', APPROVE: '批准', REJECT: '拒绝', PURCHASE: '采购', STOCK: '入库' }[a] || a)
const fmt = iso => iso ? new Date(iso).toLocaleString('zh-CN') : ''
const load = async () => {
  loading.value = true
  try {
    const d = await http.get('/purchase-requests', { params: { status: filterStatus.value, size: 50 } })
    list.value = d.list
  } finally { loading.value = false }
}
const open = async (row) => {
  if (!detailMap.value[row.id]) detailMap.value[row.id] = await http.get(`/purchase-requests/${row.id}`)
}
const action = async (id, name) => {
  await http.post(`/purchase-requests/${id}/${name}`, { comment: '操作确认', reason: '拒绝' })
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

const addItem = () => form.items.push({ name: '', qty: 1, estUnitPrice: '', sourcePlatform: 'TAOBAO', sourceUrl: '' })
const submit = async () => {
  await http.post('/purchase-requests', form)
  ElMessage.success('已提交采购申请')
  showNew.value = false
  form.reason = ''; form.items = [{ name: '', qty: 1, estUnitPrice: '', sourcePlatform: 'TAOBAO', sourceUrl: '' }]
  load()
}
onMounted(load)
</script>
<style>
.flow-node { background: var(--rms-c-bg-card); padding: 8px 12px; border-radius: 4px; text-align: center; min-width: 110px; box-shadow: 0 1px 2px rgba(0,0,0,0.05); }
.item-row { padding: 8px 0; border-bottom: 1px dashed var(--rms-c-border); }
.logistics-box { display: flex; align-items: center; gap: 8px; padding: 8px 10px; background: var(--rms-c-bg-orange); border: 1px solid var(--rms-c-border); border-radius: 4px; font-size: 13px; }
.logistics-box .tracking-no { font-family: Menlo, Consolas, monospace; font-weight: 500; color: var(--rms-c-text); letter-spacing: 0.5px; }
.progress-box { margin-top: 10px; padding: 10px 12px; background: var(--rms-c-bg-blue); border: 1px solid var(--rms-c-border); border-radius: 4px; }
.progress-box .progress-head { display: flex; align-items: center; }
</style>
