// 集中维护所有枚举码 → 中文标签 + tag 颜色的映射。
//
// 用法(新代码直接从这里 import,旧 view 里的 inline map 待下一次改动时顺手抽过来):
//   import { taskStatusLabel, taskStatusType } from '@/constants/status'
//   {{ taskStatusLabel(row.status) }}
//   <el-tag :type="taskStatusType(row.status)">
//
// 保留映射对象本身(TASK_STATUS 等),需要完整枚举(比如下拉选项)时直接遍历即可。

// ========== 任务 11 态状态机 ==========
export const TASK_STATUS = {
  NEW: '新建',
  DISPATCHED: '已派工',
  EN_ROUTE: '在途中',
  ONSITE: '到场',
  DIAGNOSED: '已诊断',
  QUOTING: '报价中',
  REPAIRING: '维修中',
  DONE: '完工',
  VERIFIED: '已验收',
  CLOSED: '已关闭',
  CANCELLED: '已取消',
}
export const taskStatusLabel = s => TASK_STATUS[s] || s || '—'
export const taskStatusType = s => ({
  NEW: 'info', DISPATCHED: 'warning', EN_ROUTE: 'warning', ONSITE: 'warning',
  DIAGNOSED: 'primary', QUOTING: 'warning', REPAIRING: 'primary',
  DONE: 'success', VERIFIED: 'success', CLOSED: '',
  CANCELLED: 'danger',
}[s] || '')

export const TASK_TYPE = {
  REPAIR: '维修', INSPECTION: '巡检', PM: 'PM', RELOCATION: '搬迁',
}
export const taskTypeLabel = t => TASK_TYPE[t] || t || '—'

// ========== 合同 ==========
export const CONTRACT_TYPE = { AMC: '包年维保', REPAIR: '维修', RELOCATION: '搬迁' }
export const contractTypeLabel = t => CONTRACT_TYPE[t] || t || '—'
export const contractTypeTagType = t => ({ AMC: 'success', REPAIR: 'warning', RELOCATION: 'info' }[t] || '')

export const CONTRACT_STATUS = {
  DRAFT: '草稿',
  PENDING_APPROVAL: '待审批',
  ACTIVE: '履约中',
  EXPIRED: '已到期',
  TERMINATED: '已终止',
  CANCELLED: '已取消',
}
export const contractStatusLabel = s => CONTRACT_STATUS[s] || s || '—'
export const contractStatusType = s => ({
  DRAFT: 'info', PENDING_APPROVAL: 'warning', ACTIVE: 'success',
  EXPIRED: '', TERMINATED: 'danger', CANCELLED: 'danger',
}[s] || '')

// ========== 发票 ==========
export const INVOICE_STATUS = { DRAFT: '草稿', ISSUED: '已开票', VOID: '已作废' }
export const invoiceStatusLabel = s => INVOICE_STATUS[s] || s || '—'

// ========== 采购(与后端状态机对齐)==========
export const PURCHASE_STATUS = {
  PENDING_REVIEW: '待审核',
  PENDING_APPROVAL: '待审批',
  APPROVED: '已批准',
  PURCHASING: '采购中',
  ARRIVED: '已到货',
  STOCKED: '已入库',
  REJECTED: '已驳回',
}
export const purchaseStatusLabel = s => PURCHASE_STATUS[s] || s || '—'
export const purchaseStatusType = s => ({
  PENDING_REVIEW: 'warning', PENDING_APPROVAL: 'warning',
  APPROVED: 'primary', PURCHASING: 'primary',
  ARRIVED: 'success', STOCKED: 'success', REJECTED: 'danger',
}[s] || '')

// ========== 服务计划(巡检/PM) ==========
export const PLAN_STATUS = {
  PENDING: '待执行',
  SCHEDULED: '已排',
  DONE: '已完成',
  SKIPPED: '已跳过',
  CANCELLED: '已取消',
}
export const planStatusLabel = s => PLAN_STATUS[s] || s || '—'
export const planStatusType = s => ({
  PENDING: 'warning', SCHEDULED: 'info',
  DONE: 'success', SKIPPED: 'info', CANCELLED: 'danger',
}[s] || '')

// ========== 知识库文档类型 ==========
export const DOC_TYPE = {
  MANUAL: '厂商手册', CASE: '历史案例', EXPERT: '专家经验', SOP: 'SOP',
}
export const docTypeLabel = t => DOC_TYPE[t] || t || '—'

// ========== 角色 ==========
export const ROLE_LABEL = { BOSS: '老板', STAFF: '后勤', ENGINEER: '工程师' }
export const roleLabel = r => ROLE_LABEL[r] || r || '—'
export const roleTagType = r => ({ BOSS: 'danger', STAFF: 'warning', ENGINEER: 'success' }[r] || 'info')
