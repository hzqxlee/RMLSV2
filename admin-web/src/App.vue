<template>
  <router-view v-if="$route.meta.public" />
  <div v-else class="layout">
    <el-aside width="220px" class="sidebar">
      <div class="logo">
        <div class="logo-main">RMSV2</div>
        <div class="logo-sub">仪器维修服务管理</div>
      </div>
      <el-menu :default-active="$route.path" router class="sidebar-menu" background-color="#001529" text-color="#bfcbd9" active-text-color="#fff">
        <el-menu-item-group title="总览">
          <el-menu-item index="/dashboard">
            <el-icon><UserFilled /></el-icon><span>工作台</span>
          </el-menu-item>
          <el-menu-item index="/my-tasks">
            <el-icon><Tickets /></el-icon><span>我的待办</span>
          </el-menu-item>
          <el-menu-item v-if="canManage" index="/data-board">
            <el-icon><DataBoard /></el-icon><span>数据看板</span>
          </el-menu-item>
        </el-menu-item-group>
        <el-menu-item-group title="业务执行">
          <el-menu-item index="/tasks">
            <el-icon><Tickets /></el-icon><span>服务任务</span>
          </el-menu-item>
          <el-menu-item index="/calendar">
            <el-icon><Calendar /></el-icon><span>服务日历</span>
          </el-menu-item>
          <el-menu-item index="/procurement">
            <el-icon><ShoppingCart /></el-icon><span>采购申请</span>
          </el-menu-item>
          <el-menu-item index="/warehouse">
            <el-icon><Box /></el-icon><span>仓库库存</span>
          </el-menu-item>
        </el-menu-item-group>
        <el-menu-item-group title="财务与报告" v-if="canManage">
          <el-menu-item index="/finance">
            <el-icon><Money /></el-icon><span>财务管理</span>
          </el-menu-item>
        </el-menu-item-group>
        <el-menu-item-group title="AI 与知识">
          <el-menu-item index="/knowledge">
            <el-icon><Reading /></el-icon><span>知识库</span>
          </el-menu-item>
          <el-menu-item index="/ai-lab">
            <el-icon><MagicStick /></el-icon><span>AI 实验台</span>
          </el-menu-item>
        </el-menu-item-group>
        <el-menu-item-group title="系统" v-if="canManage">
          <el-menu-item v-if="isBoss" index="/employees">
            <el-icon><User /></el-icon><span>员工管理</span>
          </el-menu-item>
          <el-menu-item index="/admin">
            <el-icon><Setting /></el-icon><span>系统管理</span>
          </el-menu-item>
        </el-menu-item-group>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <div class="brand">RMSV2 · 管理台</div>
        <div class="right-area">
          <el-badge :value="unreadCount" :hidden="unreadCount === 0" style="margin-right:8px">
            <el-button link @click="$router.push('/my-tasks')" style="padding:4px">🔔</el-button>
          </el-badge>
          <el-tag size="small" :type="aiStatus === 'ok' ? 'success' : 'danger'">AI: {{ aiStatus }}</el-tag>
          <el-dropdown @command="onUserCmd">
            <span class="user">
              {{ auth.user?.realName || auth.user?.username || '—' }}
              <span v-if="auth.roleLabel" style="color:#909399; margin-left:4px">· {{ auth.roleLabel }}</span>
              <el-icon style="margin-left:4px"><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="logout"><el-icon><SwitchButton /></el-icon>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </div>
</template>
<script setup>
import { ref, onMounted, computed, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from './api/http'
import { useAuthStore } from './stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const aiStatus = ref('...')
const unreadCount = ref(0)

// 权限相关计算属性：roles 是 JWT 里的数组
const hasRole = r => (auth.user?.roles || []).includes(r)
const canManage = computed(() => hasRole('BOSS') || hasRole('STAFF'))
const canSeeAssets = computed(() => canManage.value || hasRole('ENGINEER'))
const isEngineer = computed(() => hasRole('ENGINEER') && !canManage.value)
const isBoss = computed(() => hasRole('BOSS'))

async function loadHeader() {
  if (!auth.isLoggedIn) return
  try { await http.get('/ai/health'); aiStatus.value = 'ok' } catch (e) { aiStatus.value = '断开' }
  await loadTodoCount()
}

/**
 * 角标数 = 我的待办里的条数，按角色算：
 *  - 工程师：未完结任务
 *  - 后勤：待派工 + 待审核采购(PENDING_REVIEW) + 待执行采购(APPROVED)
 *  - 老板：待审批合同(DRAFT/PENDING_APPROVAL) + 待审批采购(PENDING_APPROVAL) + 待审批差旅(PENDING)
 */
async function loadTodoCount() {
  try {
    if (isEngineer.value) {
      const d = await http.get('/stats/me')
      unreadCount.value = Number(d.kpi?.openCount || 0)
    } else if (hasRole('BOSS')) {
      // 老板：合同审批 + 采购（审核+审批两段都在老板）+ 差旅审批
      const [pending, draft, procReview, procApprove, exp] = await Promise.all([
        http.get('/contracts', { params: { page: 1, size: 1, status: 'PENDING_APPROVAL' } }).catch(() => ({ total: 0 })),
        http.get('/contracts', { params: { page: 1, size: 1, status: 'DRAFT' } }).catch(() => ({ total: 0 })),
        http.get('/purchase-requests', { params: { page: 1, size: 1, status: 'PENDING_REVIEW' } }).catch(() => ({ total: 0 })),
        http.get('/purchase-requests', { params: { page: 1, size: 1, status: 'PENDING_APPROVAL' } }).catch(() => ({ total: 0 })),
        http.get('/cost/expense/pending').catch(() => []),
      ])
      unreadCount.value = Number(pending.total || 0) + Number(draft.total || 0)
        + Number(procReview.total || 0) + Number(procApprove.total || 0)
        + (Array.isArray(exp) ? exp.length : 0)
    } else if (hasRole('STAFF')) {
      // 后勤：派工 + 采购执行（老板审批通过后）
      const [approved, kb] = await Promise.all([
        http.get('/purchase-requests', { params: { page: 1, size: 1, status: 'APPROVED' } }).catch(() => ({ total: 0 })),
        http.get('/tasks/kanban').catch(() => ({})),
      ])
      const unassigned = (kb.NEW || []).filter(t => !t.primaryEngineerId).length
      unreadCount.value = unassigned + Number(approved.total || 0)
    } else {
      unreadCount.value = 0
    }
  } catch (_) { unreadCount.value = 0 }
}
onMounted(loadHeader)
watch(() => auth.token, (t) => { if (t) loadHeader() })

async function onUserCmd(cmd) {
  if (cmd === 'logout') {
    try {
      await ElMessageBox.confirm('确定退出登录？', '提示', { type: 'warning' })
    } catch (_) { return }
    try { await http.post('/auth/logout') } catch (_) {}
    auth.logout()
    ElMessage.success('已退出')
    router.replace('/login')
  }
}
</script>
<style>
/* ============================================
   RMSV2 全局 · 设计令牌 + 字体系统
   ============================================ */
:root {
  /* === 字体尺寸（统一入口） === */
  --rms-font-xs: 11px;    /* 辅助说明 */
  --rms-font-sm: 12px;    /* 次级标签 */
  --rms-font-base: 13px;  /* 正文 + 表格 */
  --rms-font-md: 14px;    /* 卡片标题 */
  --rms-font-lg: 16px;    /* 三级标题 */
  --rms-font-xl: 20px;    /* 页面标题 */
  --rms-font-display: 24px; /* KPI 数值 */

  /* === 字重 === */
  --rms-fw-normal: 400;
  --rms-fw-medium: 500;
  --rms-fw-bold: 600;

  /* === 颜色 === */
  --rms-c-text: #1f2d3d;
  --rms-c-text-sub: #606266;
  --rms-c-text-weak: #909399;
  --rms-c-text-placeholder: #c0c4cc;
  --rms-c-border: #ebeef5;
  --rms-c-bg: #f5f7fa;
  --rms-c-success: #67c23a;
  --rms-c-warning: #e6a23c;
  --rms-c-danger: #f56c6c;
  --rms-c-primary: #409eff;
  --rms-c-info: #909399;

  /* === Element Plus 变量覆盖（让所有组件字号听话） === */
  --el-font-size-base: var(--rms-font-base);
  --el-font-size-small: var(--rms-font-sm);
  --el-font-size-extra-small: var(--rms-font-xs);
  --el-font-size-medium: var(--rms-font-md);
  --el-font-size-large: var(--rms-font-lg);
  --el-font-size-extra-large: var(--rms-font-xl);
  --el-border-radius-base: 4px;
  --el-text-color-primary: var(--rms-c-text);
  --el-text-color-regular: var(--rms-c-text-sub);
  --el-text-color-secondary: var(--rms-c-text-weak);
}

/* === 字体族 + 全局重置 === */
html, body, #app { height: 100%; margin: 0; background: var(--rms-c-bg); }
body {
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", "Source Han Sans CN", "Noto Sans CJK SC", sans-serif;
  font-size: var(--rms-font-base);
  color: var(--rms-c-text);
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  font-variant-numeric: tabular-nums; /* 数字等宽，表格对齐漂亮 */
}

/* === 标题层级（统一） === */
.el-main h2 {
  margin: 0 0 16px;
  color: var(--rms-c-text);
  font-size: var(--rms-font-xl);
  font-weight: var(--rms-fw-bold);
  line-height: 1.3;
  display: flex;
  align-items: center;
  gap: 10px;
}
.el-main h2 .el-tag { font-weight: var(--rms-fw-normal); font-size: var(--rms-font-sm); }
.el-main h3 { margin: 16px 0 10px; font-size: var(--rms-font-lg); font-weight: var(--rms-fw-bold); color: var(--rms-c-text); }
.el-main h4 { margin: 12px 0 6px; font-size: var(--rms-font-md); font-weight: var(--rms-fw-bold); color: var(--rms-c-text); }
.el-main p { font-size: var(--rms-font-base); line-height: 1.6; color: var(--rms-c-text-sub); margin: 0 0 8px; }

/* === 布局 === */
.layout { display: flex; height: 100vh; }
.sidebar { background: #001529; color: #fff; overflow-y: auto; }
.logo {
  height: 60px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  color: #fff;
  border-bottom: 1px solid #1f3a5f;
}
.logo-main { font-weight: var(--rms-fw-bold); font-size: var(--rms-font-lg); line-height: 1.1; letter-spacing: 1px; }
.logo-sub { font-size: var(--rms-font-xs); color: #8fb3e0; line-height: 1.2; letter-spacing: 2px; margin-top: 2px; }
.sidebar-menu { border: 0 !important; }
.sidebar-menu .el-menu-item-group__title {
  color: #5a7c9f !important;
  font-size: var(--rms-font-xs) !important;
  padding-left: 24px !important;
  letter-spacing: 1px;
  font-weight: var(--rms-fw-bold);
  text-transform: uppercase;
}
.sidebar-menu .el-menu-item {
  font-size: var(--rms-font-base);
  height: 42px;
  line-height: 42px;
}
.sidebar-menu .el-menu-item .el-icon {
  font-size: 16px;
  margin-right: 8px;
  width: 18px;
  vertical-align: middle;
}
.sidebar-menu .el-menu-item.is-active { background: #1890ff !important; color: #fff !important; }
.sidebar-menu .el-menu-item.is-active .el-icon { color: #fff !important; }
.header { background: #fff; border-bottom: 1px solid var(--rms-c-border); display: flex; justify-content: space-between; align-items: center; padding: 0 20px; height: 60px; }
.header .brand { font-weight: var(--rms-fw-bold); font-size: var(--rms-font-md); color: var(--rms-c-text); }
.right-area { display: flex; align-items: center; gap: 12px; font-size: var(--rms-font-base); color: var(--rms-c-text-sub); }
.right-area .user { color: var(--rms-c-text); font-weight: var(--rms-fw-medium); }
.el-main { background: var(--rms-c-bg); padding: 20px; }

/* === 页面工具栏 === */
.page-toolbar { display: flex; gap: 10px; align-items: center; margin-bottom: 12px; flex-wrap: wrap; font-size: var(--rms-font-base); }
.page-toolbar .spacer { flex: 1; }

/* === KPI 卡（等高对齐） === */
.kpi-row { margin-bottom: 16px; display: flex; flex-wrap: wrap; }
.kpi-row .el-col { display: flex; }
.kpi-row .el-card { width: 100%; display: flex; flex-direction: column; }
.kpi-row .el-card__body {
  padding: 18px 20px !important;
  height: 100px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  box-sizing: border-box;
}
.kpi-label {
  font-size: var(--rms-font-sm);
  color: var(--rms-c-text-weak);
  font-weight: var(--rms-fw-normal);
  letter-spacing: 0.3px;
  line-height: 1.2;
}
.kpi-value {
  font-size: var(--rms-font-display);
  font-weight: var(--rms-fw-bold);
  margin-top: 6px;
  color: var(--rms-c-text);
  line-height: 1.2;
  font-feature-settings: "tnum";
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.kpi-value.sm { font-size: var(--rms-font-lg); }
.kpi-sub {
  font-size: var(--rms-font-xs);
  color: var(--rms-c-text-weak);
  margin-top: 4px;
  font-weight: var(--rms-fw-normal);
  min-height: 14px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* === 卡片 === */
.el-card { border-radius: 6px; box-shadow: 0 1px 3px rgba(0,0,0,0.04); border-color: var(--rms-c-border); }
.el-card__header {
  background: #fafbfc;
  padding: 12px 18px;
  font-weight: var(--rms-fw-bold);
  color: var(--rms-c-text);
  font-size: var(--rms-font-md);
  border-bottom: 1px solid var(--rms-c-border);
}
.el-card__body { padding: 16px 18px; font-size: var(--rms-font-base); color: var(--rms-c-text-sub); }

/* === 表格（统一字号 + 行高 + 对齐，所有行等高） === */
.el-table {
  font-size: var(--rms-font-base) !important;
  color: var(--rms-c-text-sub);
}
.el-table th {
  background: #fafbfc !important;
  font-weight: var(--rms-fw-bold) !important;
  color: var(--rms-c-text) !important;
  font-size: var(--rms-font-base) !important;
  height: 44px !important;
  padding: 0 !important;
}
/* 关键：所有 tbody 行固定高度，内容垂直居中；单行、多行、tag、进度条全部等高 */
.el-table tbody tr > td {
  height: 52px !important;
  padding: 0 !important;
  font-size: var(--rms-font-base) !important;
  vertical-align: middle !important;
  box-sizing: border-box;
}
.el-table--small tbody tr > td { height: 48px !important; }
.el-table .cell {
  padding-left: 12px !important;
  padding-right: 12px !important;
  line-height: 1.4 !important;
}
/* 2 行内容（主文字 + 灰副文字）自动换行依然在 52px 内垂直居中 */
.el-table .cell > div + div { margin-top: 2px; }

.el-table--clickable tbody tr { cursor: pointer; }
.el-table--clickable tbody tr:hover > td { background: #f0f9ff !important; }

/* === 描述列表（详情页用） === */
.el-descriptions__label {
  font-size: var(--rms-font-base) !important;
  color: var(--rms-c-text-weak) !important;
  font-weight: var(--rms-fw-normal) !important;
  background: #fafbfc !important;
}
.el-descriptions__content {
  font-size: var(--rms-font-base) !important;
  color: var(--rms-c-text) !important;
}

/* === Tabs === */
.el-tabs__item {
  font-size: var(--rms-font-base) !important;
  font-weight: var(--rms-fw-medium) !important;
  color: var(--rms-c-text-sub) !important;
}
.el-tabs__item.is-active { color: var(--rms-c-primary) !important; font-weight: var(--rms-fw-bold) !important; }

/* === 标签统一（size=small 就是 sm 字号） === */
.el-tag--small { font-size: var(--rms-font-xs) !important; height: 20px !important; line-height: 18px !important; }
.el-tag { font-size: var(--rms-font-sm) !important; font-weight: var(--rms-fw-medium) !important; }

/* === 按钮 === */
.el-button--small { font-size: var(--rms-font-sm) !important; }
.el-button { font-size: var(--rms-font-base); font-weight: var(--rms-fw-medium); }

/* === 输入框/选择器 === */
.el-input--small .el-input__inner, .el-select--small .el-select__wrapper { font-size: var(--rms-font-base) !important; }

/* === 成本行 === */
.cost-row { display: flex; justify-content: space-between; padding: 7px 0; font-size: var(--rms-font-base); color: var(--rms-c-text-sub); }
.cost-row b { color: var(--rms-c-text); font-weight: var(--rms-fw-bold); font-feature-settings: "tnum"; }
.cost-row.total { border-top: 2px solid #dcdfe6; margin-top: 6px; padding-top: 10px; font-size: var(--rms-font-md); }

/* === AI 徽章 === */
.ai-badge {
  background: linear-gradient(135deg, #722ed1, #1890ff) !important;
  color: #fff !important;
  border: 0 !important;
  font-size: var(--rms-font-xs) !important;
}

/* === 风险/提示条 === */
.warn-item {
  padding: 10px 0;
  border-bottom: 1px dashed var(--rms-c-border);
  font-size: var(--rms-font-base);
  color: var(--rms-c-text-sub);
}
.warn-item:last-child { border-bottom: 0; }

/* === 徽章数字 === */
.el-badge__content { font-size: var(--rms-font-xs) !important; }

/* === 时间线 === */
.el-timeline-item__timestamp { font-size: var(--rms-font-sm) !important; color: var(--rms-c-text-weak) !important; }
.el-timeline-item__content { font-size: var(--rms-font-base) !important; color: var(--rms-c-text); }

/* === 空状态 === */
.el-empty__description p { font-size: var(--rms-font-sm) !important; }

/* === 分页 === */
.el-pagination { font-size: var(--rms-font-base) !important; }

/* === 抽屉标题 === */
.el-drawer__title { font-size: var(--rms-font-lg) !important; font-weight: var(--rms-fw-bold) !important; }

/* === 对话框标题 === */
.el-dialog__title { font-size: var(--rms-font-lg) !important; font-weight: var(--rms-fw-bold) !important; }

/* === 进度条 === */
.el-progress { font-size: var(--rms-font-sm); }

/* === 下拉菜单 === */
.el-select-dropdown__item { font-size: var(--rms-font-base) !important; }
</style>
