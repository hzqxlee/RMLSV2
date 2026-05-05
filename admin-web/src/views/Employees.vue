<template>
  <div v-loading="loading">
    <h2>员工管理 <el-tag type="info" size="small">账号 · 角色 · 密码</el-tag></h2>

    <el-row :gutter="16" class="kpi-row">
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">员工总数</div>
          <div class="kpi-value">{{ kpi.total }}</div>
          <div class="kpi-sub">在职 {{ kpi.active }} · 停用 {{ kpi.disabled }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">老板</div>
          <div class="kpi-value">{{ kpi.boss }}</div>
          <div class="kpi-sub">BOSS 角色</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">后勤</div>
          <div class="kpi-value">{{ kpi.staff }}</div>
          <div class="kpi-sub">STAFF 角色</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card>
          <div class="kpi-label">工程师</div>
          <div class="kpi-value">{{ kpi.engineer }}</div>
          <div class="kpi-sub">ENGINEER 角色</div>
        </el-card>
      </el-col>
    </el-row>

    <el-card>
      <div class="page-toolbar">
        <el-input v-model="filters.keyword" placeholder="搜索用户名 / 姓名 / 手机 / 邮箱" clearable style="width:280px" @keyup.enter="reload" />
        <el-select v-model="filters.role" placeholder="全部角色" clearable style="width:140px" @change="reload">
          <el-option label="老板" value="BOSS" />
          <el-option label="后勤" value="STAFF" />
          <el-option label="工程师" value="ENGINEER" />
        </el-select>
        <el-select v-model="filters.status" placeholder="全部状态" clearable style="width:140px" @change="reload">
          <el-option label="在职" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" @click="reload"><el-icon><Search /></el-icon>搜索</el-button>
        <span class="spacer"></span>
        <el-button type="primary" @click="openCreate"><el-icon><Plus /></el-icon>新增员工</el-button>
      </div>

      <el-table :data="rows" size="small">
        <el-table-column prop="username" label="用户名" width="140" />
        <el-table-column prop="realName" label="姓名" width="120" />
        <el-table-column label="角色" width="100">
          <template #default="{row}">
            <el-tag size="small" :type="roleTagType(row.roleCode)">{{ row.roleName || row.roleCode || '—' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="phone" label="手机" width="140" />
        <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '在职' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="170">
          <template #default="{row}">
            <span>{{ fmtTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" align="center">
          <template #default="{row}">
            <el-button size="small" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" link type="warning" @click="openReset(row)">重置密码</el-button>
            <el-button size="small" link :type="row.status === 1 ? 'danger' : 'success'" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div style="margin-top:12px; text-align:right">
        <el-pagination
          layout="total, prev, pager, next, sizes"
          :total="total"
          :page-size="filters.size"
          :current-page="filters.page"
          :page-sizes="[10, 20, 50, 100]"
          @current-change="onPage"
          @size-change="onSize"
        />
      </div>
    </el-card>

    <!-- 新增 / 编辑 弹窗 -->
    <el-dialog v-model="formVisible" :title="formMode === 'create' ? '新增员工' : '编辑员工'" width="560px">
      <el-form :model="form" :rules="formRules" ref="formRef" label-width="100px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="formMode === 'edit'" placeholder="登录名，创建后不可改" />
        </el-form-item>
        <el-form-item v-if="formMode === 'create'" label="初始密码" prop="password">
          <el-input v-model="form.password" show-password placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" />
        </el-form-item>
        <el-form-item label="角色" prop="roleCode">
          <el-select v-model="form.roleCode" style="width:100%">
            <el-option label="老板 (BOSS)" value="BOSS" />
            <el-option label="后勤 (STAFF)" value="STAFF" />
            <el-option label="工程师 (ENGINEER)" value="ENGINEER" />
          </el-select>
        </el-form-item>
        <el-form-item label="手机">
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码弹窗 -->
    <el-dialog v-model="resetVisible" title="重置密码" width="420px">
      <el-form :model="resetForm" :rules="resetRules" ref="resetFormRef" label-width="90px">
        <el-form-item label="目标用户">
          <span style="color:var(--rms-c-text-sub)">{{ resetForm.username }} · {{ resetForm.realName }}</span>
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="resetForm.newPassword" show-password placeholder="至少 6 位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="warning" :loading="saving" @click="submitReset">重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { roleLabel, roleTagType } from '../constants/status'

const auth = useAuthStore()

const loading = ref(false)
const saving = ref(false)
const rows = ref([])
const total = ref(0)
const filters = reactive({ keyword: '', role: '', status: null, page: 1, size: 20 })

const kpi = reactive({ total: 0, active: 0, disabled: 0, boss: 0, staff: 0, engineer: 0 })

async function reload() {
  loading.value = true
  try {
    const params = { page: filters.page, size: filters.size }
    if (filters.keyword) params.keyword = filters.keyword
    if (filters.role) params.role = filters.role
    if (filters.status !== null && filters.status !== '') params.status = filters.status
    const d = await http.get('/employees', { params })
    rows.value = d.list || []
    total.value = Number(d.total || 0)
  } finally { loading.value = false }
}

async function loadKpi() {
  const s = await http.get('/employees/stats')
  kpi.total = Number(s.total || 0)
  kpi.active = Number(s.active || 0)
  kpi.disabled = Number(s.disabled || 0)
  kpi.boss = Number(s.boss || 0)
  kpi.staff = Number(s.staff || 0)
  kpi.engineer = Number(s.engineer || 0)
}

function onPage(p) { filters.page = p; reload() }
function onSize(s) { filters.size = s; filters.page = 1; reload() }

// role label/tag 颜色统一从 constants/status 取

function fmtTime(t) {
  if (!t) return '—'
  return String(t).replace('T', ' ').substring(0, 16)
}

// 新增 / 编辑
const formVisible = ref(false)
const formMode = ref('create') // 'create' | 'edit'
const formRef = ref(null)
const form = reactive({ id: null, username: '', password: '', realName: '', roleCode: 'ENGINEER', phone: '', email: '' })
const formRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请设置初始密码', trigger: 'blur' },
             { min: 6, message: '密码至少 6 位', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  roleCode: [{ required: true, message: '请选择角色', trigger: 'change' }],
}
function openCreate() {
  formMode.value = 'create'
  Object.assign(form, { id: null, username: '', password: '', realName: '', roleCode: 'ENGINEER', phone: '', email: '' })
  formVisible.value = true
}
function openEdit(row) {
  formMode.value = 'edit'
  Object.assign(form, {
    id: row.id, username: row.username, password: '', realName: row.realName || '',
    roleCode: row.roleCode || 'ENGINEER', phone: row.phone || '', email: row.email || '',
  })
  formVisible.value = true
}
async function submitForm() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (formMode.value === 'create') {
      await http.post('/employees', {
        username: form.username, password: form.password, realName: form.realName,
        roleCode: form.roleCode, phone: form.phone, email: form.email,
      })
      ElMessage.success('创建成功')
    } else {
      await http.put(`/employees/${form.id}`, {
        realName: form.realName, roleCode: form.roleCode,
        phone: form.phone, email: form.email,
      })
      ElMessage.success('保存成功')
    }
    formVisible.value = false
    await Promise.all([reload(), loadKpi()])
  } finally { saving.value = false }
}

// 重置密码
const resetVisible = ref(false)
const resetFormRef = ref(null)
const resetForm = reactive({ id: null, username: '', realName: '', newPassword: '' })
const resetRules = {
  newPassword: [{ required: true, message: '请输入新密码', trigger: 'blur' },
                { min: 6, message: '至少 6 位', trigger: 'blur' }],
}
function openReset(row) {
  Object.assign(resetForm, { id: row.id, username: row.username, realName: row.realName, newPassword: '' })
  resetVisible.value = true
}
async function submitReset() {
  await resetFormRef.value.validate()
  saving.value = true
  try {
    await http.post(`/employees/${resetForm.id}/reset-password`, { newPassword: resetForm.newPassword })
    ElMessage.success('密码已重置')
    resetVisible.value = false
  } finally { saving.value = false }
}

async function toggleStatus(row) {
  const action = row.status === 1 ? '停用' : '启用'
  try {
    await ElMessageBox.confirm(`确定${action}员工 ${row.realName || row.username}?`, '提示', {
      type: row.status === 1 ? 'warning' : 'info',
    })
  } catch (_) { return }
  await http.post(`/employees/${row.id}/toggle-status`)
  ElMessage.success(`已${action}`)
  await Promise.all([reload(), loadKpi()])
}

onMounted(async () => {
  await Promise.all([reload(), loadKpi()])
})
</script>
