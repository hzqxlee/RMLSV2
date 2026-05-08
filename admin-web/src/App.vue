<template>
  <router-view v-if="$route.meta.public" />
  <div v-else class="layout" :class="{ 'is-dark': isDark }">
    <el-aside width="220px" class="sidebar">
      <div class="logo">
        <div class="logo-icon">R</div>
        <div class="logo-text">
          <div class="logo-main">RMSV2</div>
          <div class="logo-sub">仪器维修服务管理</div>
        </div>
      </div>
      <el-menu :default-active="$route.path" router class="sidebar-menu">
        <el-menu-item-group title="业务执行">
          <el-menu-item index="/dashboard">
            <el-icon><UserFilled /></el-icon><span>工作台</span>
          </el-menu-item>
          <el-menu-item index="/my-tasks">
            <el-icon><Tickets /></el-icon><span>我的待办</span>
          </el-menu-item>
          <el-menu-item v-if="canManage" index="/contracts">
            <el-icon><Document /></el-icon><span>合同管理</span>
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
        <div></div>
        <div class="right-area">
          <el-tooltip :content="isDark ? '切换浅色模式' : '切换深色模式'" placement="bottom">
            <div class="theme-toggle" @click="toggleTheme">
              <el-icon :size="16"><Moon v-if="!isDark" /><Sunny v-else /></el-icon>
            </div>
          </el-tooltip>
          <el-badge :value="unreadCount" :hidden="unreadCount === 0" style="margin-right:8px">
            <el-button link @click="$router.push('/my-tasks')" style="padding:4px"><el-icon><Bell /></el-icon></el-button>
          </el-badge>
          <el-tooltip :content="'AI: ' + aiStatus" placement="bottom">
            <div class="ai-status" :class="{ online: aiStatus === 'ok' }">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <rect x="3" y="8" width="18" height="12" rx="3"/>
                <circle cx="9" cy="14" r="1.5" fill="currentColor" stroke="none"/>
                <circle cx="15" cy="14" r="1.5" fill="currentColor" stroke="none"/>
                <path d="M9 18h6"/>
                <path d="M12 3v3"/>
                <circle cx="12" cy="2" r="1" fill="currentColor" stroke="none"/>
              </svg>
              <span class="ai-dot"></span>
            </div>
          </el-tooltip>
          <el-dropdown @command="onUserCmd">
            <span class="user">
              {{ auth.user?.realName || auth.user?.username || '—' }}
              <span v-if="auth.roleLabel" style="color:var(--rms-c-text-weak); margin-left:4px">{{ auth.roleLabel }}</span>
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

// ── 主题切换 ──────────────────────────────────────────────
const isDark = ref(false)

function applyTheme(dark) {
  isDark.value = dark
  if (dark) {
    document.documentElement.classList.add('dark')
  } else {
    document.documentElement.classList.remove('dark')
  }
  localStorage.setItem('rms-theme', dark ? 'dark' : 'light')
}

function toggleTheme() {
  applyTheme(!isDark.value)
}

// 初始化主题
const savedTheme = localStorage.getItem('rms-theme')
if (savedTheme === 'dark') {
  applyTheme(true)
} else if (!savedTheme && window.matchMedia('(prefers-color-scheme: dark)').matches) {
  applyTheme(true)
}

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
      await ElMessageBox.confirm('确定要退出当前账号吗？', '退出登录', {
        type: 'warning',
        confirmButtonText: '退出',
        cancelButtonText: '取消',
      })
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
   浅色主题（默认）
   ============================================ */
:root {
  /* === 字体尺寸 === */
  --rms-font-xs: 11px;
  --rms-font-sm: 12px;
  --rms-font-base: 14px;
  --rms-font-md: 14px;
  --rms-font-lg: 16px;
  --rms-font-xl: 22px;
  --rms-font-display: 28px;

  /* === 字重 === */
  --rms-fw-normal: 400;
  --rms-fw-medium: 500;
  --rms-fw-bold: 600;

  /* === 浅色主题颜色 === */
  --rms-c-text: #1a1a2e;
  --rms-c-text-sub: #555770;
  --rms-c-text-weak: #8f90a6;
  --rms-c-text-placeholder: #babadf;
  --rms-c-border: #e8e8ed;
  --rms-c-bg: #f7f7fa;
  --rms-c-bg-card: #ffffff;
  --rms-c-bg-hover: #f0f0f5;
  --rms-c-bg-sidebar: #ffffff;
  --rms-c-bg-header: #ffffff;
  --rms-c-success: #34c759;
  --rms-c-warning: #f5a623;
  --rms-c-danger: #ff3b5c;
  --rms-c-primary: #4f6ef7;
  --rms-c-info: #8f90a6;
  --rms-c-active-bg: #eef1fe;
  --rms-c-scrollbar: #d0d0d8;

  /* 语义色浅底（日历/采购/任务等状态标识） */
  --rms-c-bg-blue: #e6f4ff;
  --rms-c-bg-green: #f0f9eb;
  --rms-c-bg-red: #fef0f0;
  --rms-c-bg-orange: #fff7e6;

  /* === Element Plus 变量覆盖 === */
  --el-font-size-base: var(--rms-font-base);
  --el-font-size-small: var(--rms-font-sm);
  --el-font-size-extra-small: var(--rms-font-xs);
  --el-font-size-medium: var(--rms-font-md);
  --el-font-size-large: var(--rms-font-lg);
  --el-font-size-extra-large: var(--rms-font-xl);
  --el-border-radius-base: 8px;
  --el-text-color-primary: var(--rms-c-text);
  --el-text-color-regular: var(--rms-c-text-sub);
  --el-text-color-secondary: var(--rms-c-text-weak);
  --el-color-primary: var(--rms-c-primary);
}

/* ============================================
   深色主题 — 同时覆盖自定义变量 + EP 变量
   ============================================ */
:root.dark {
  /* 自定义变量 */
  --rms-c-text: #e4e4ec;
  --rms-c-text-sub: #a8a8be;
  --rms-c-text-weak: #6e6e88;
  --rms-c-text-placeholder: #4a4a60;
  --rms-c-border: #2a2a3e;
  --rms-c-bg: #12121e;
  --rms-c-bg-card: #1a1a2e;
  --rms-c-bg-hover: #22223a;
  --rms-c-bg-sidebar: #16162a;
  --rms-c-bg-header: #16162a;
  --rms-c-success: #30d158;
  --rms-c-warning: #ffb340;
  --rms-c-danger: #ff4560;
  --rms-c-primary: #6b8aff;
  --rms-c-info: #6e6e88;
  --rms-c-active-bg: #1e2650;
  --rms-c-scrollbar: #3a3a50;

  /* 语义色浅底 */
  --rms-c-bg-blue: #1a2744;
  --rms-c-bg-green: #1a2e1a;
  --rms-c-bg-red: #2e1a1a;
  --rms-c-bg-orange: #2e2418;

  /* Element Plus 核心变量 */
  --el-bg-color: var(--rms-c-bg-card);
  --el-bg-color-overlay: var(--rms-c-bg-card);
  --el-bg-color-page: var(--rms-c-bg);
  --el-text-color-primary: var(--rms-c-text);
  --el-text-color-regular: var(--rms-c-text-sub);
  --el-text-color-secondary: var(--rms-c-text-weak);
  --el-text-color-placeholder: var(--rms-c-text-placeholder);
  --el-border-color: var(--rms-c-border);
  --el-border-color-light: var(--rms-c-border);
  --el-border-color-lighter: var(--rms-c-border);
  --el-border-color-extra-light: var(--rms-c-border);
  --el-border-color-dark: var(--rms-c-border);
  --el-fill-color: var(--rms-c-bg-hover);
  --el-fill-color-light: var(--rms-c-bg-hover);
  --el-fill-color-lighter: var(--rms-c-bg);
  --el-fill-color-extra-light: var(--rms-c-bg);
  --el-fill-color-blank: var(--rms-c-bg-card);
  --el-mask-color: rgba(0,0,0,0.6);
  --el-mask-color-extra-light: rgba(0,0,0,0.3);

  /* EP 组件背景 */
  --el-disabled-bg-color: #1e1e30;
}

/* === 字体族 + 全局重置 === */
html, body, #app { height: 100%; margin: 0; background: var(--rms-c-bg); }
body {
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", "Source Han Sans CN", "Noto Sans CJK SC", sans-serif;
  font-size: var(--rms-font-base);
  color: var(--rms-c-text);
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  font-variant-numeric: tabular-nums;
}

/* === 标题层级 === */
.el-main h2 {
  margin: 0 0 20px;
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
.sidebar {
  background: var(--rms-c-bg-sidebar);
  color: var(--rms-c-text);
  overflow-y: auto;
  border-right: 1px solid var(--rms-c-border);
}
.logo {
  height: 64px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 20px;
  border-bottom: 1px solid var(--rms-c-border);
}
.logo-icon {
  width: 32px; height: 32px;
  background: linear-gradient(135deg, var(--rms-c-primary), #7c5cfc);
  color: #fff;
  border-radius: 8px;
  display: flex; align-items: center; justify-content: center;
  font-weight: 700; font-size: 16px; letter-spacing: -0.5px;
  flex-shrink: 0;
}
.logo-text { display: flex; flex-direction: column; }
.logo-main { font-weight: var(--rms-fw-bold); font-size: var(--rms-font-md); color: var(--rms-c-text); line-height: 1.2; }
.logo-sub { font-size: var(--rms-font-xs); color: var(--rms-c-text-weak); line-height: 1.2; margin-top: 1px; }

.sidebar-menu { border: 0 !important; padding: 8px 0; background: transparent !important; }
.sidebar-menu .el-menu-item-group__title {
  color: var(--rms-c-text-weak) !important;
  font-size: 10px !important;
  padding: 16px 20px 6px !important;
  letter-spacing: 1.5px;
  font-weight: var(--rms-fw-bold);
  text-transform: uppercase;
}
.sidebar-menu .el-menu-item {
  font-size: var(--rms-font-base);
  height: 40px;
  line-height: 40px;
  margin: 2px 8px;
  border-radius: 8px;
  color: var(--rms-c-text-sub) !important;
  background: transparent !important;
}
.sidebar-menu .el-menu-item:hover {
  background: var(--rms-c-bg-hover) !important;
  color: var(--rms-c-text) !important;
}
.sidebar-menu .el-menu-item .el-icon {
  font-size: 17px;
  margin-right: 10px;
  width: 18px;
  vertical-align: middle;
  color: var(--rms-c-text-weak);
}
.sidebar-menu .el-menu-item.is-active {
  background: var(--rms-c-active-bg) !important;
  color: var(--rms-c-primary) !important;
  font-weight: var(--rms-fw-medium);
}
.sidebar-menu .el-menu-item.is-active .el-icon { color: var(--rms-c-primary) !important; }

.header {
  background: var(--rms-c-bg-header);
  box-shadow: 0 1px 4px rgba(0,0,0,0.08);
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 24px;
  height: 56px;
  z-index: 1;
}
.right-area { display: flex; align-items: center; gap: 12px; font-size: var(--rms-font-base); color: var(--rms-c-text-sub); }
.right-area .user { color: var(--rms-c-text); font-weight: var(--rms-fw-medium); cursor: pointer; }
.theme-toggle {
  width: 32px; height: 32px;
  border-radius: 8px;
  display: flex; align-items: center; justify-content: center;
  cursor: pointer;
  color: var(--rms-c-primary);
  background: var(--rms-c-active-bg);
  border: 1px solid transparent;
  transition: all 0.2s;
  font-size: 0;
}
.theme-toggle:hover {
  background: var(--rms-c-primary);
  color: #fff;
}
.ai-status {
  position: relative;
  display: flex; align-items: center; justify-content: center;
  width: 32px; height: 32px;
  border-radius: 8px;
  color: var(--rms-c-text-weak);
  cursor: default;
}
.ai-status.online { color: var(--rms-c-success); }
.ai-dot {
  position: absolute;
  top: 4px; right: 4px;
  width: 7px; height: 7px;
  border-radius: 50%;
  background: var(--rms-c-danger);
  border: 1.5px solid var(--rms-c-bg-header);
}
.ai-status.online .ai-dot { background: var(--rms-c-success); }
.el-main { background: var(--rms-c-bg); padding: 24px; }

/* === 页面工具栏 === */
.page-toolbar { display: flex; gap: 10px; align-items: center; margin-bottom: 16px; flex-wrap: wrap; font-size: var(--rms-font-base); }
.page-toolbar .spacer { flex: 1; }

/* === KPI 卡 === */
.kpi-row { margin-bottom: 20px; display: flex; flex-wrap: wrap; }
.kpi-row .el-col { display: flex; }
.kpi-row .el-card { width: 100%; display: flex; flex-direction: column; }
.kpi-row .el-card__body {
  padding: 18px 22px !important;
  min-height: 122px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  box-sizing: border-box;
  overflow: visible;
}
.kpi-label {
  font-size: var(--rms-font-sm);
  color: var(--rms-c-text-weak);
  font-weight: var(--rms-fw-normal);
  letter-spacing: 0.3px;
  line-height: 1.2;
  flex-shrink: 0;
}
.kpi-value {
  font-size: var(--rms-font-display);
  font-weight: var(--rms-fw-bold);
  margin-top: 6px;
  color: var(--rms-c-text);
  line-height: 1.35;
  min-height: 38px;
  display: flex;
  align-items: center;
  font-feature-settings: "tnum";
  white-space: nowrap;
  overflow: visible;
  text-overflow: ellipsis;
  flex-shrink: 0;
  padding-bottom: 2px;
  box-sizing: border-box;
}
.kpi-value.sm { font-size: var(--rms-font-lg); }
.kpi-sub {
  font-size: var(--rms-font-xs);
  color: var(--rms-c-text-weak);
  margin-top: 4px;
  font-weight: var(--rms-fw-normal);
  min-height: 16px;
  line-height: 1.35;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  flex-shrink: 0;
}

/* === 卡片 === */
.el-card {
  border-radius: 12px;
  box-shadow: 0 1px 3px rgba(0,0,0,0.06), 0 0 0 1px rgba(0,0,0,0.02);
  border-color: transparent;
  overflow: hidden;
  background: var(--rms-c-bg-card) !important;
}
:root.dark .el-card {
  box-shadow: 0 1px 3px rgba(0,0,0,0.3), 0 0 0 1px rgba(255,255,255,0.05);
}
.el-card__header {
  background: transparent;
  padding: 14px 20px;
  font-weight: var(--rms-fw-bold);
  color: var(--rms-c-text);
  font-size: var(--rms-font-md);
  border-bottom: 1px solid var(--rms-c-border);
}
.el-card__body { padding: 18px 20px; font-size: var(--rms-font-base); color: var(--rms-c-text-sub); }

/* === 表格 === */
.el-table {
  font-size: var(--rms-font-base) !important;
  color: var(--rms-c-text-sub);
  --el-table-border-color: var(--rms-c-border);
  --el-table-bg-color: var(--rms-c-bg-card);
  --el-table-tr-bg-color: var(--rms-c-bg-card);
  --el-table-header-bg-color: transparent;
  --el-table-row-hover-bg-color: var(--rms-c-bg-hover);
  --el-table-current-row-bg-color: var(--rms-c-bg-hover);
  --el-table-expanded-cell-bg-color: var(--rms-c-bg-card);
}
.el-table th {
  background: transparent !important;
  font-weight: var(--rms-fw-bold) !important;
  color: var(--rms-c-text-weak) !important;
  font-size: var(--rms-font-sm) !important;
  height: 44px !important;
  padding: 0 !important;
  letter-spacing: 0.2px;
}
.el-table tbody tr > td {
  height: 56px !important;
  padding: 0 !important;
  font-size: var(--rms-font-base) !important;
  vertical-align: middle !important;
  box-sizing: border-box;
  background: var(--rms-c-bg-card) !important;
  color: var(--rms-c-text-sub) !important;
  border-bottom-color: var(--rms-c-border) !important;
}
.el-table--small tbody tr > td { height: 52px !important; }
.el-table .cell {
  padding-left: 14px !important;
  padding-right: 14px !important;
  line-height: 1.5 !important;
}
.el-table .cell > div + div { margin-top: 2px; }
.el-table--clickable tbody tr { cursor: pointer; }
.el-table--clickable tbody tr:hover > td { background: var(--rms-c-bg-hover) !important; }
/* 深色模式下表格内嵌内容背景 */
:root.dark .el-table__expanded-cell { background: var(--rms-c-bg-card) !important; }
/* 空数据背景 */
.el-table__empty-block { background: var(--rms-c-bg-card) !important; }

/* === 描述列表 === */
.el-descriptions__label {
  font-size: var(--rms-font-base) !important;
  color: var(--rms-c-text-weak) !important;
  font-weight: var(--rms-fw-normal) !important;
  background: var(--rms-c-bg) !important;
}
.el-descriptions__content {
  font-size: var(--rms-font-base) !important;
  color: var(--rms-c-text) !important;
}

/* === Tabs === */
.el-tabs__item {
  font-size: var(--rms-font-base) !important;
  font-weight: var(--rms-fw-medium) !important;
  color: var(--rms-c-text-weak) !important;
}
.el-tabs__item.is-active { color: var(--rms-c-primary) !important; font-weight: var(--rms-fw-bold) !important; }

/* === 标签 === */
.el-tag {
  display: inline-flex !important;
  align-items: center !important;
  justify-content: center !important;
  vertical-align: middle;
  font-size: var(--rms-font-sm) !important;
  font-weight: var(--rms-fw-medium) !important;
  border-radius: 6px;
  line-height: 20px !important;
  box-sizing: border-box;
  overflow: visible !important;
}
.el-tag--small {
  min-width: 26px;
  height: 28px !important;
  padding: 3px 8px 4px !important;
  font-size: var(--rms-font-sm) !important;
  line-height: 20px !important;
  border-radius: 6px !important;
}
.el-tag__content {
  display: inline-flex;
  align-items: center;
  line-height: 20px !important;
  min-height: 20px;
  white-space: nowrap;
  overflow: visible !important;
}

/* === 按钮 === */
.el-button--small { font-size: var(--rms-font-sm) !important; border-radius: 8px !important; }
.el-button { font-size: var(--rms-font-base); font-weight: var(--rms-fw-medium); border-radius: 8px; }
/* 深色模式下 default 按钮背景 */
:root.dark .el-button--default {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
  color: var(--rms-c-text) !important;
}
:root.dark .el-button--default:hover {
  background: var(--rms-c-bg-hover) !important;
  border-color: var(--rms-c-primary) !important;
  color: var(--rms-c-primary) !important;
}

/* === 输入框/选择器 === */
.el-input--small .el-input__inner, .el-select--small .el-select__wrapper { font-size: var(--rms-font-base) !important; }
.el-input__wrapper {
  border-radius: 8px !important;
  background: var(--rms-c-bg-card) !important;
  box-shadow: 0 0 0 1px var(--rms-c-border) inset !important;
}
.el-input__wrapper:hover { box-shadow: 0 0 0 1px var(--rms-c-text-weak) inset !important; }
.el-input__wrapper.is-focus { box-shadow: 0 0 0 1px var(--rms-c-primary) inset !important; }
.el-input__inner { color: var(--rms-c-text) !important; background: transparent !important; }
.el-select__wrapper {
  border-radius: 8px !important;
  background: var(--rms-c-bg-card) !important;
  box-shadow: 0 0 0 1px var(--rms-c-border) inset !important;
}
.el-select__wrapper:hover { box-shadow: 0 0 0 1px var(--rms-c-text-weak) inset !important; }
.el-select__wrapper.is-focus { box-shadow: 0 0 0 1px var(--rms-c-primary) inset !important; }
.el-select__placeholder { color: var(--rms-c-text-placeholder) !important; }
.el-select__selected-item .el-select__placeholder { color: var(--rms-c-text) !important; }
/* textarea */
.el-textarea__inner {
  background: var(--rms-c-bg-card) !important;
  color: var(--rms-c-text) !important;
  border-color: var(--rms-c-border) !important;
}

/* === 成本行 === */
.cost-row { display: flex; justify-content: space-between; padding: 8px 0; font-size: var(--rms-font-base); color: var(--rms-c-text-sub); }
.cost-row b { color: var(--rms-c-text); font-weight: var(--rms-fw-bold); font-feature-settings: "tnum"; }
.cost-row.total { border-top: 2px solid var(--rms-c-border); margin-top: 6px; padding-top: 10px; font-size: var(--rms-font-md); }

/* === AI 徽章 === */
.ai-badge {
  background: linear-gradient(135deg, #7c5cfc, var(--rms-c-primary)) !important;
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
.el-badge__content {
  display: inline-flex !important;
  align-items: center !important;
  justify-content: center !important;
  min-width: 22px;
  height: 22px !important;
  padding: 2px 7px 3px !important;
  font-size: var(--rms-font-sm) !important;
  line-height: 18px !important;
  box-sizing: border-box;
  overflow: visible !important;
}

/* === 时间线 === */
.el-timeline-item__timestamp { font-size: var(--rms-font-sm) !important; color: var(--rms-c-text-weak) !important; }
.el-timeline-item__content { font-size: var(--rms-font-base) !important; color: var(--rms-c-text); }

/* === 空状态 === */
.el-empty__description p { font-size: var(--rms-font-sm) !important; }

/* === 分页 === */
.el-pagination { font-size: var(--rms-font-base) !important; }
.el-pagination button { background: var(--rms-c-bg-card) !important; color: var(--rms-c-text-sub) !important; }
.el-pager li { background: var(--rms-c-bg-card) !important; color: var(--rms-c-text-sub) !important; }
.el-pager li.is-active { color: var(--rms-c-primary) !important; }

/* === 抽屉 === */
.el-drawer__title { font-size: var(--rms-font-lg) !important; font-weight: var(--rms-fw-bold) !important; }
.el-drawer { background: var(--rms-c-bg-card) !important; }
.el-drawer__header { color: var(--rms-c-text) !important; border-bottom: 1px solid var(--rms-c-border) !important; }

/* === 对话框 === */
.el-dialog {
  border-radius: 16px !important;
  overflow: hidden;
  background: var(--rms-c-bg-card) !important;
}
.el-dialog__title { font-size: var(--rms-font-lg) !important; font-weight: var(--rms-fw-bold) !important; color: var(--rms-c-text) !important; }
.el-dialog__header { padding: 20px 24px 16px !important; border-bottom: 1px solid var(--rms-c-border); }
.el-dialog__body { padding: 20px 24px !important; color: var(--rms-c-text-sub) !important; }
.el-dialog__footer { padding: 12px 24px 20px !important; }

/* === 进度条 === */
.el-progress { font-size: var(--rms-font-sm); }

/* === 下拉菜单 === */
.el-select-dropdown__item { font-size: var(--rms-font-base) !important; }
.el-popper { border-radius: 10px !important; }
.el-select-dropdown,
.el-dropdown__popper,
.el-popper.is-light {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
}
.el-select-dropdown__item {
  color: var(--rms-c-text-sub) !important;
}
.el-select-dropdown__item.hover, .el-select-dropdown__item:hover {
  background: var(--rms-c-bg-hover) !important;
}
.el-select-dropdown__item.is-selected {
  color: var(--rms-c-primary) !important;
  font-weight: var(--rms-fw-bold) !important;
}
.el-dropdown-menu {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
}
.el-dropdown-menu__item {
  color: var(--rms-c-text-sub) !important;
}
.el-dropdown-menu__item:hover {
  background: var(--rms-c-bg-hover) !important;
  color: var(--rms-c-text) !important;
}

/* === 消息提示 === */
.el-message {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
}
.el-message__content { color: var(--rms-c-text) !important; }

/* === 消息弹窗 === */
.el-message-box {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
}
.el-message-box__title { color: var(--rms-c-text) !important; }
.el-message-box__content { color: var(--rms-c-text-sub) !important; }
.el-message-box__btns .el-button--default {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
  color: var(--rms-c-text) !important;
}

/* === Popover / Tooltip === */
.el-popover.el-popper {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
  color: var(--rms-c-text) !important;
}
.el-tooltip__popper.is-dark {
  background: #2a2a3e !important;
}
.el-tooltip__popper.is-light {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
  color: var(--rms-c-text) !important;
}

/* === Upload === */
.el-upload-dragger {
  background: var(--rms-c-bg) !important;
  border-color: var(--rms-c-border) !important;
}
.el-upload-dragger:hover {
  border-color: var(--rms-c-primary) !important;
}

/* === DatePicker === */
.el-date-editor .el-input__wrapper {
  background: var(--rms-c-bg-card) !important;
}
.el-picker-panel {
  background: var(--rms-c-bg-card) !important;
  border-color: var(--rms-c-border) !important;
  color: var(--rms-c-text) !important;
}
.el-picker-panel__body { color: var(--rms-c-text) !important; }
.el-date-table td.today .el-date-table-cell__text { color: var(--rms-c-primary) !important; }

/* === 滚动条美化 === */
::-webkit-scrollbar { width: 6px; height: 6px; }
::-webkit-scrollbar-track { background: transparent; }
::-webkit-scrollbar-thumb { background: var(--rms-c-scrollbar); border-radius: 3px; }
::-webkit-scrollbar-thumb:hover { background: var(--rms-c-text-weak); }
</style>
