<template>
  <div v-loading="loading">
    <div style="display:flex; align-items:center; gap:12px; margin-bottom:10px">
      <el-button @click="$router.back()">← 返回</el-button>
      <h2 style="margin:0" v-if="customer">{{ customer.name }}</h2>
    </div>
    <el-card v-if="customer">
      <template #header>
        <span>基本信息</span>
        <el-button v-if="auth.canManage" size="small" type="primary" link style="float:right" @click="openEditCustomer"><el-icon><Edit /></el-icon>编辑</el-button>
      </template>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="信用代码">{{ customer.creditCode || '—' }}</el-descriptions-item>
        <el-descriptions-item label="级别">{{ customer.customerLevel || '—' }}</el-descriptions-item>
        <el-descriptions-item label="行业">{{ customer.industry || '—' }}</el-descriptions-item>
        <el-descriptions-item label="区域">{{ customer.regionName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="地址" :span="2">{{ customer.address || '—' }}</el-descriptions-item>
        <el-descriptions-item label="开票抬头" :span="3">{{ customer.invoiceTitle || '—' }}</el-descriptions-item>
      </el-descriptions>

      <el-tabs v-model="tab" style="margin-top:16px">
        <el-tab-pane label="合同" name="contract">
          <div class="page-toolbar">
            <div class="spacer"></div>
            <el-button v-if="auth.canManage" type="primary" size="small" @click="openCreateContract">
              <el-icon><Plus /></el-icon>新增合同
            </el-button>
          </div>
          <el-table :data="contracts" size="small">
            <el-table-column prop="contractNo" label="合同号" width="160" />
            <el-table-column label="类型" width="90">
              <template #default="{row}"><el-tag size="small" :type="typeTag(row.contractType)">{{ typeLabel(row.contractType) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{row}"><el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="起止日期" min-width="200">
              <template #default="{row}">{{ row.startDate || '—' }} ~ {{ row.endDate || '—' }}</template>
            </el-table-column>
            <el-table-column v-if="auth.canManage" label="金额" width="140" align="right">
              <template #default="{row}">¥ {{ fmtAmount(row.amount) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="80">
              <template #default="{row}">
                <el-button size="small" link type="primary" @click="gotoContract(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="仪器清单" name="inst">
          <div class="page-toolbar customer-instruments-toolbar">
            <div class="spacer"></div>
            <el-button size="small" :loading="exporting" @click="doExport"><el-icon><Download /></el-icon>导出Excel</el-button>
            <el-button v-if="auth.canManage" size="small" type="success" @click="importVisible = true"><el-icon><Upload /></el-icon>导入Excel</el-button>
            <el-button v-if="auth.canManage" type="primary" size="small" @click="openCreateInstrument">
              <el-icon><Plus /></el-icon>新增仪器
            </el-button>
          </div>
          <el-table :data="instruments" size="small" class="customer-instruments-table">
            <el-table-column prop="qrCode" label="二维码" width="140" />
            <el-table-column label="品牌/型号">
              <template #default="{row}">{{ row.brand }} {{ row.model }}</template>
            </el-table-column>
            <el-table-column prop="category" label="类别" width="120" />
            <el-table-column prop="serialNo" label="序列号" width="140" />
            <el-table-column label="合同状态" min-width="240">
              <template #default="{row}">
                <template v-if="coverageOf(row).contractId">
                  <el-tag size="small" :type="coverageOf(row).tag">{{ coverageOf(row).label }}</el-tag>
                  <el-button size="small" link type="primary" @click="$router.push(`/contracts/${coverageOf(row).contractId}`)" style="margin-left:6px">
                    {{ coverageOf(row).contractNo }}
                  </el-button>
                  <div v-if="coverageOf(row).hint" style="font-size:11px; color:var(--rms-c-text-weak)">{{ coverageOf(row).hint }}</div>
                </template>
                <el-tag v-else size="small" :type="coverageOf(row).tag">{{ coverageOf(row).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column
              label="操作"
              width="170"
              align="right"
              header-align="right"
              class-name="customer-instrument-actions-column"
              header-class-name="customer-instrument-actions-header"
            >
              <template #default="{row}">
                <div class="customer-instrument-actions">
                  <el-button size="small" link type="primary" @click="$router.push(`/instruments/${row.id}`)">详情</el-button>
                  <el-button v-if="auth.canManage" size="small" link type="warning" @click="openRepair(row)">
                    <el-icon><Phone /></el-icon>报修
                  </el-button>
                  <el-button v-if="auth.canManage" size="small" link type="danger" @click="removeInstrument(row)">
                    <el-icon><Delete /></el-icon>删除
                  </el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="站点" name="site">
          <div class="page-toolbar">
            <div class="spacer"></div>
            <el-button v-if="auth.canManage" type="primary" size="small" @click="openCreateSite">
              <el-icon><Plus /></el-icon>新增站点
            </el-button>
          </div>
          <el-empty v-if="sites.length === 0" description="暂无站点" :image-size="60" />
          <el-table v-else :data="sites" size="small">
            <el-table-column prop="name" label="名称" min-width="160" />
            <el-table-column prop="code" label="编码" width="120" />
            <el-table-column prop="address" label="地址" show-overflow-tooltip />
            <el-table-column prop="floor" label="楼层/位置" width="140" />
            <el-table-column prop="accessNote" label="进出说明" show-overflow-tooltip />
            <el-table-column label="操作" width="140">
              <template #default="{row}">
                <el-button v-if="auth.canManage" size="small" link type="primary" @click="openEditSite(row)">编辑</el-button>
                <el-button v-if="auth.canManage" size="small" link type="danger" @click="removeSite(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="历史任务" name="tasks">
          <el-table :data="tasks" size="small" class="el-table--clickable" @row-click="r => $router.push(`/tasks/${r.id}`)">
            <el-table-column prop="taskNo" label="任务号" width="140" />
            <el-table-column prop="taskType" label="类型" width="100" />
            <el-table-column prop="faultDesc" label="描述" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column label="操作" width="80">
              <template #default="{row}">
                <el-button size="small" link type="primary" @click.stop="$router.push(`/tasks/${row.id}`)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="联系人" name="contact">
          <div class="page-toolbar">
            <div class="spacer"></div>
            <el-button v-if="auth.canManage" type="primary" size="small" @click="openCreateContact">
              <el-icon><Plus /></el-icon>新增联系人
            </el-button>
          </div>
          <el-empty v-if="contacts.length === 0" description="暂无联系人" :image-size="60" />
          <el-table v-else :data="contacts" size="small">
            <el-table-column prop="name" label="姓名" min-width="100" />
            <el-table-column prop="position" label="职务" width="120" />
            <el-table-column prop="phone" label="电话" width="140" />
            <el-table-column prop="phone2" label="备用电话" width="140" />
            <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip />
            <el-table-column label="主要" width="80">
              <template #default="{row}">
                <el-tag v-if="row.isPrimary === 1" size="small" type="success">主要</el-tag>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="可审批" width="80">
              <template #default="{row}">
                <el-tag v-if="row.canApprove === 1" size="small" type="warning">是</el-tag>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column v-if="auth.canManage" label="操作" width="190" align="right">
              <template #default="{row}">
                <el-button size="small" link type="primary" @click="openEditContact(row)">编辑</el-button>
                <el-button v-if="row.isPrimary !== 1" size="small" link type="success" @click="setPrimaryContact(row)">设为主要</el-button>
                <el-button size="small" link type="danger" @click="removeContact(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 新增合同（客户字段预锁定为当前客户） -->
    <el-dialog v-model="createContractVisible" :title="`为 ${customer?.shortName || customer?.name || ''} 新建合同`" width="640px">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="100px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="合同类型" prop="contractType">
              <el-select v-model="form.contractType" style="width:100%" @change="onContractTypeChange">
                <el-option value="AMC" label="包年维保（AMC）" />
                <el-option value="REPAIR" label="按次维修" />
                <el-option value="RELOCATION" label="搬迁项目" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="合同金额" prop="amount">
              <el-input-number v-model="form.amount" :min="0" :precision="2" :step="1000" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="合同模板">
              <el-select v-model="form.templateId" clearable placeholder="选一个内置模板，会自动填入服务范围和付款条款" :disabled="!form.contractType" style="width:100%" @change="onTemplateChange">
                <el-option v-for="t in filteredTemplates" :key="t.id" :value="t.id" :label="t.name">
                  <div style="line-height:1.3">
                    <div style="font-weight:500">{{ t.name }}</div>
                    <div style="font-size:12px; color:var(--rms-c-text-weak)">{{ t.description }}</div>
                  </div>
                </el-option>
              </el-select>
            </el-form-item>
          </el-col>
          <template v-if="form.contractType === 'AMC'">
            <el-col :span="12">
              <el-form-item label="开始日期" prop="startDate">
                <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="结束日期" prop="endDate">
                <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="报告周期">
                <el-select v-model="form.reportCycle" style="width:100%">
                  <el-option value="MONTHLY" label="月报" />
                  <el-option value="QUARTERLY" label="季报" />
                  <el-option value="SEMI_ANNUAL" label="半年报" />
                  <el-option value="ANNUAL" label="年报" />
                  <el-option value="NONE" label="无" />
                </el-select>
              </el-form-item>
            </el-col>
          </template>
          <el-col :span="12" v-if="form.contractType === 'REPAIR'">
            <el-form-item label="维修质保期" prop="warrantyMonths">
              <el-select v-model="form.warrantyMonths" placeholder="请选择" style="width:100%">
                <el-option v-for="m in WARRANTY_MONTHS_OPTIONS" :key="m" :value="m" :label="m + ' 个月'" />
              </el-select>
              <div style="font-size:12px; color:var(--rms-c-text-weak); margin-top:4px">
                维修完工后的免费保修期限
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="签订日期">
              <el-date-picker v-model="form.signedDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="付款条款">
              <el-input v-model="form.paymentTerms" placeholder="如：签约后 30 天付 50%，验收付 40%，质保期满付 10%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="createContractVisible = false">取消</el-button>
        <el-button :loading="drafting" @click="downloadDraft"><el-icon><Document /></el-icon>下载初稿 Word</el-button>
        <el-button type="primary" :loading="submitting" @click="submitContract">保存为草稿</el-button>
      </template>
    </el-dialog>

    <!-- 新增仪器（客户已锁定为当前客户） -->
    <el-dialog v-model="createInstrumentVisible" :title="`为 ${customer?.shortName || customer?.name || ''} 新增仪器`" width="640px">
      <el-form :model="instForm" :rules="instRules" ref="instFormRef" label-width="90px">
        <el-row :gutter="12">
          <el-col :span="24">
            <el-form-item label="所属客户">
              <el-input :model-value="customer?.name || ''" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="站点">
              <el-select v-model="instForm.siteId" placeholder="可选" clearable style="width:100%">
                <el-option v-for="s in sites" :key="s.id" :value="s.id" :label="s.name + (s.address ? ' · ' + s.address : '')" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="品牌" prop="brand">
              <el-input v-model="instForm.brand" placeholder="如 Agilent / Shimadzu" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="型号" prop="model">
              <el-input v-model="instForm.model" placeholder="如 HP6890" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="序列号">
              <el-input v-model="instForm.serialNo" placeholder="SN" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="类别">
              <el-input v-model="instForm.category" placeholder="如 色谱-气相" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="资产编号">
              <el-input v-model="instForm.assetNo" placeholder="客户内部资产编号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="备注">
              <el-input v-model="instForm.remark" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="createInstrumentVisible = false">取消</el-button>
        <el-button type="primary" :loading="instSubmitting" @click="submitInstrument">保存</el-button>
      </template>
    </el-dialog>

    <!-- 报修（客户+仪器都已锁定） -->
    <el-dialog v-model="repairVisible" :title="`为 ${repairInstrument?.brand || ''} ${repairInstrument?.model || ''} 新建报修`" width="600px">
      <el-form :model="repair" :rules="repairRules" ref="repairFormRef" label-width="90px">
        <el-form-item label="客户">
          <el-input :model-value="customer?.name || ''" disabled />
        </el-form-item>
        <el-form-item label="仪器">
          <el-input :model-value="(repairInstrument?.brand || '') + ' ' + (repairInstrument?.model || '') + (repairInstrument?.serialNo ? ' · SN ' + repairInstrument.serialNo : '')" disabled />
        </el-form-item>
        <el-form-item v-if="repairCoverage" label="覆盖状态">
          <div class="coverage-hint"
            :style="{background: repairCoverage.covered ? 'var(--rms-c-active-bg)' : 'var(--rms-c-bg-red)', color: repairCoverage.covered ? 'var(--rms-c-primary)' : 'var(--rms-c-danger)'}">
            <el-tag size="small" :type="repairCoverage.type === 'AMC' ? 'success' : (repairCoverage.type === 'WARRANTY' ? 'warning' : 'info')" style="margin-right:6px">
              {{ repairCoverage.type === 'AMC' ? 'AMC 合同内' : (repairCoverage.type === 'WARRANTY' ? '维修质保期内' : '无覆盖') }}
            </el-tag>
            {{ repairCoverage.description }}
          </div>
        </el-form-item>
        <el-form-item label="故障描述" prop="faultDesc">
          <el-input v-model="repair.faultDesc" type="textarea" :rows="3" placeholder="简要描述故障现象，如：开机报 Err 23，点火不成功" />
        </el-form-item>
        <el-form-item label="紧急度">
          <el-radio-group v-model="repair.priority">
            <el-radio value="NORMAL">普通</el-radio>
            <el-radio value="URGENT">紧急</el-radio>
            <el-radio value="CRITICAL">重大</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="计费方式">
          <el-radio-group v-model="repair.isFree">
            <el-radio :value="1" :disabled="!repairCoverage?.covered">合同内免费</el-radio>
            <el-radio :value="0">客户自费</el-radio>
          </el-radio-group>
          <div v-if="!repairCoverage?.covered" style="font-size:12px; color:var(--rms-c-text-weak); margin-top:4px">
            未覆盖的仪器默认客户自费；如需转合同内，请先在本页「合同」tab 新建维修合同
          </div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="repair.remark" type="textarea" :rows="2" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="repairVisible = false">取消</el-button>
        <el-button type="primary" :loading="repairSubmitting" @click="submitRepair">创建报修</el-button>
      </template>
    </el-dialog>

    <!-- 站点 新建/编辑 -->
    <el-dialog v-model="siteDialogVisible" :title="siteEditing ? '编辑站点' : `为 ${customer?.shortName || customer?.name || ''} 新增站点`" width="540px">
      <el-form :model="siteForm" :rules="siteRules" ref="siteFormRef" label-width="100px">
        <el-form-item label="站点名称" prop="name">
          <el-input v-model="siteForm.name" placeholder="如：主楼实验室 / 化学楼 3 楼" />
        </el-form-item>
        <el-form-item label="站点编码">
          <el-input v-model="siteForm.code" placeholder="可选，客户内部编号" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="siteForm.address" placeholder="详细地址" />
        </el-form-item>
        <el-form-item label="楼层/位置">
          <el-input v-model="siteForm.floor" placeholder="如：3 楼 305 室" />
        </el-form-item>
        <el-form-item label="进出说明">
          <el-input v-model="siteForm.accessNote" type="textarea" :rows="2" placeholder="如：门禁需前台登记、工程师需带工牌" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="siteDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="siteSubmitting" @click="submitSite">保存</el-button>
      </template>
    </el-dialog>

    <!-- 导入仪器弹窗 -->
    <el-dialog v-model="importVisible" title="导入仪器" width="520px">
      <div style="margin-bottom:16px">
        <el-button size="small" @click="downloadTemplate"><el-icon><Download /></el-icon>下载导入模板</el-button>
        <span style="font-size:12px; color:var(--rms-c-text-weak); margin-left:8px">请按模板格式填写后上传，客户将自动设为当前客户</span>
      </div>
      <el-upload
        :action="importUrl"
        :headers="importHeaders"
        :show-file-list="true"
        :limit="1"
        :before-upload="beforeImport"
        :on-success="onImportSuccess"
        :on-error="onImportError"
        :on-exceed="() => ElMessage.warning('只能上传一个文件')"
        :on-remove="() => importResult = null"
        accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        drag
      >
        <el-icon style="font-size:40px; color:var(--rms-c-text-placeholder)"><UploadFilled /></el-icon>
        <div style="margin-top:8px">拖拽 .xlsx 文件到此处，或<em>点击上传</em></div>
      </el-upload>
      <div v-if="importResult" style="margin-top:16px">
        <el-alert v-if="importResult.errorCount === 0" type="success" :closable="false"
          :title="'成功导入 ' + importResult.successCount + ' 条仪器'" />
        <el-alert v-else type="warning" :closable="false"
          :title="'成功 ' + importResult.successCount + ' 条，失败 ' + importResult.errorCount + ' 条'">
          <div style="max-height:200px; overflow-y:auto; font-size:12px; margin-top:8px">
            <div v-for="e in importResult.errors" :key="e.rowNumber" style="color:var(--rms-c-warning); margin-bottom:4px">
              {{ e.message }}
            </div>
          </div>
        </el-alert>
      </div>
      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 联系人 -->
    <el-dialog v-model="contactDialogVisible" :title="contactEditing ? '编辑联系人' : '新增联系人'" width="520px">
      <el-form :model="contactForm" :rules="contactRules" ref="contactFormRef" label-width="90px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="姓名" prop="name">
              <el-input v-model="contactForm.name" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="职务">
              <el-input v-model="contactForm.position" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="电话" prop="phone">
              <el-input v-model="contactForm.phone" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="备用电话">
              <el-input v-model="contactForm.phone2" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="邮箱">
              <el-input v-model="contactForm.email" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="主要联系人">
              <el-switch v-model="contactForm.isPrimary" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="可审批">
              <el-switch v-model="contactForm.canApprove" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="contactDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="contactSubmitting" @click="submitContact">保存</el-button>
      </template>
    </el-dialog>

    <!-- 编辑客户 -->
    <el-dialog v-model="editCustomerDlg" title="编辑客户信息" width="600px">
      <el-form :model="editCustomerForm" label-width="90px">
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="客户名称"><el-input v-model="editCustomerForm.name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="简称"><el-input v-model="editCustomerForm.shortName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="信用代码"><el-input v-model="editCustomerForm.creditCode" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="行业"><el-input v-model="editCustomerForm.industry" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="区域代码"><el-input v-model="editCustomerForm.region" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="区域名称"><el-input v-model="editCustomerForm.regionName" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="地址"><el-input v-model="editCustomerForm.address" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="开票抬头"><el-input v-model="editCustomerForm.invoiceTitle" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="editCustomerDlg = false">取消</el-button>
        <el-button type="primary" :loading="editCustomerSaving" @click="saveEditCustomer">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Document, Phone, Download, Upload, UploadFilled } from '@element-plus/icons-vue'
import http, { httpGetBlob, httpPostBlob } from '../api/http'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const customer = ref(null)
const instruments = ref([])
const contracts = ref([])
const tasks = ref([])
const contacts = ref([])
const tab = ref('contract')
const loading = ref(false)
const editCustomerDlg = ref(false)
const editCustomerForm = ref({})
const editCustomerSaving = ref(false)

const typeLabelMap = { AMC: '年保', REPAIR: '维修', RELOCATION: '搬迁' }
const typeLabel = t => typeLabelMap[t] || t || '—'
const typeTag = t => ({ AMC: 'success', REPAIR: 'warning', RELOCATION: 'info' }[t] || '')
const statusLabelMap = { DRAFT: '草稿', PENDING_APPROVAL: '待审批', ACTIVE: '履约中', EXPIRED: '已到期', TERMINATED: '已终止', CANCELLED: '已取消' }
const statusLabel = s => statusLabelMap[s] || s || '—'
const statusTag = s => ({ ACTIVE: 'success', PENDING_APPROVAL: 'warning', DRAFT: 'info', EXPIRED: '', TERMINATED: 'danger', CANCELLED: 'info' }[s] || '')
const fmtAmount = a => a == null ? '—' : Number(a).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const gotoContract = (row) => router.push(`/contracts/${row.id}`)

// 按优先级判定单台仪器的合同状态：AMC → 维修质保 → 合同待生效 → 无合同。
function coverageOf(row) {
  if (row.amcContractId) {
    return {
      state: 'AMC', label: '包年维保中', tag: 'success',
      contractId: row.amcContractId, contractNo: row.amcContractNo,
      hint: row.amcEndDate ? '至 ' + row.amcEndDate : '',
    }
  }
  if (row.lastFinishedAt) {
    const months = row.lastWarrantyMonths != null ? Number(row.lastWarrantyMonths) : 6
    const finished = new Date(row.lastFinishedAt)
    const warrantyEnd = new Date(finished); warrantyEnd.setMonth(warrantyEnd.getMonth() + months)
    if (warrantyEnd >= new Date()) {
      return {
        state: 'WARRANTY', label: '维修质保中', tag: 'warning',
        contractId: row.lastContractId, contractNo: row.lastContractNo,
        hint: '上次维修质保至 ' + warrantyEnd.toISOString().slice(0, 10),
      }
    }
  }
  if (row.pendingContractId) {
    const typeLabelMap = { AMC: '包年维保', REPAIR: '维修', RELOCATION: '搬迁' }
    const statusLabelMap = { DRAFT: '草稿', PENDING_APPROVAL: '待审批' }
    const hintParts = []
    if (row.pendingContractType) hintParts.push(typeLabelMap[row.pendingContractType] || row.pendingContractType)
    if (row.pendingContractStatus && statusLabelMap[row.pendingContractStatus]) hintParts.push(statusLabelMap[row.pendingContractStatus])
    else if (row.pendingStartDate) hintParts.push('将于 ' + row.pendingStartDate + ' 生效')
    return {
      state: 'PENDING', label: '合同待生效', tag: 'info',
      contractId: row.pendingContractId, contractNo: row.pendingContractNo,
      hint: hintParts.join(' · '),
    }
  }
  return { state: 'NONE', label: '无合同', tag: 'info', contractId: null, contractNo: null, hint: '' }
}

const loadAll = async () => {
  loading.value = true
  try {
    const id = route.params.id
    customer.value = await http.get(`/customers/${id}`)
    instruments.value = await http.get(`/customers/${id}/instruments`)
    await Promise.all([loadContracts(), loadSites()])
    const t = await http.get('/tasks', { params: { customerId: id, size: 50 } })
    tasks.value = t.list
    await loadContacts()
  } finally { loading.value = false }
}
const loadContracts = async () => {
  contracts.value = await http.get(`/customers/${route.params.id}/contracts`)
}
const loadInstruments = async () => {
  instruments.value = await http.get(`/customers/${route.params.id}/instruments`)
}
const loadSites = async () => {
  try { sites.value = await http.get(`/customers/${route.params.id}/sites`) } catch (_) { sites.value = [] }
}
const loadContacts = async () => {
  try { contacts.value = await http.get(`/customers/${route.params.id}/contacts`) } catch (_) { contacts.value = [] }
}
onMounted(loadAll)

// ── 编辑客户 ─────────────────────────────────
const openEditCustomer = () => {
  editCustomerForm.value = {
    name: customer.value.name,
    shortName: customer.value.shortName,
    creditCode: customer.value.creditCode,
    industry: customer.value.industry,
    customerLevel: customer.value.customerLevel,
    region: customer.value.region,
    regionName: customer.value.regionName,
    address: customer.value.address,
    invoiceTitle: customer.value.invoiceTitle,
  }
  editCustomerDlg.value = true
}
const saveEditCustomer = async () => {
  editCustomerSaving.value = true
  try {
    await http.put(`/customers/${route.params.id}`, editCustomerForm.value)
    ElMessage.success('已保存')
    editCustomerDlg.value = false
    customer.value = await http.get(`/customers/${route.params.id}`)
  } finally { editCustomerSaving.value = false }
}

// ── 新增仪器（客户已锁定） ─────────────────────────────────
const createInstrumentVisible = ref(false)
const instSubmitting = ref(false)
const instFormRef = ref(null)
const sites = ref([])
const emptyInstForm = () => ({
  siteId: null, brand: '', model: '', serialNo: '',
  category: '', assetNo: '', remark: '',
})
const instForm = ref(emptyInstForm())
const instRules = {
  brand: [{ required: true, message: '请输入品牌', trigger: 'blur' }],
  model: [{ required: true, message: '请输入型号', trigger: 'blur' }],
}
async function openCreateInstrument() {
  instForm.value = emptyInstForm()
  createInstrumentVisible.value = true
  try {
    sites.value = await http.get(`/customers/${route.params.id}/sites`)
  } catch (_) { sites.value = [] }
}
async function submitInstrument() {
  await instFormRef.value.validate()
  instSubmitting.value = true
  try {
    const payload = { ...instForm.value, customerId: Number(route.params.id) }
    const id = await http.post('/instruments', payload)
    ElMessage.success('仪器已创建')
    createInstrumentVisible.value = false
    await loadInstruments()
    router.push(`/instruments/${id}`)
  } finally { instSubmitting.value = false }
}

function instrumentName(row) {
  return `${row.brand || ''} ${row.model || ''}`.trim() || row.serialNo || row.qrCode || '该仪器'
}

async function removeInstrument(row) {
  try {
    await ElMessageBox.confirm(
      `确定要删除 ${instrumentName(row)} 吗？删除后该仪器将从清单中隐藏，历史任务记录会保留。`,
      '删除仪器',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      }
    )
  } catch (_) { return }
  await http.delete(`/instruments/${row.id}`)
  ElMessage.success('仪器已删除')
  await loadInstruments()
}

// ── 导入导出 Excel ────────────────────────────────────────
const exporting = ref(false)
const importVisible = ref(false)
const importResult = ref(null)
const importUrl = computed(() => '/api/instruments/import?customerId=' + route.params.id)
const importHeaders = computed(() => {
  const token = localStorage.getItem('rms.token')
  return token ? { Authorization: 'Bearer ' + token } : {}
})

async function doExport() {
  exporting.value = true
  try {
    const res = await httpGetBlob('/instruments/export', {
      params: { customerId: route.params.id },
    })
    const blob = new Blob([res.data], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
    const name = (customer.value?.shortName || customer.value?.name || '仪器') + '-仪器列表.xlsx'
    triggerDownload(blob, name)
  } catch (e) {
    ElMessage.error('导出失败：' + (e?.message || '未知错误'))
  } finally { exporting.value = false }
}

function beforeImport(file) {
  if (!file.name.endsWith('.xlsx')) {
    ElMessage.error('仅支持 .xlsx 格式'); return false
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('文件不能超过 5MB'); return false
  }
  importResult.value = null
  return true
}

async function onImportSuccess(res) {
  // el-upload on-success receives raw JSON, not unwrapped by http.js
  if (res.code !== 0) {
    ElMessage.error(res.msg || '导入失败'); return
  }
  importResult.value = res.data
  if (res.data.errorCount === 0) {
    ElMessage.success(`成功导入 ${res.data.successCount} 条仪器`)
  } else if (res.data.successCount > 0) {
    ElMessage.warning(`成功 ${res.data.successCount} 条，失败 ${res.data.errorCount} 条`)
  }
  await loadInstruments()
}

function onImportError(err) {
  ElMessage.error('上传失败：' + (err?.message || '网络错误'))
}

async function downloadTemplate() {
  try {
    const res = await httpGetBlob('/instruments/import-template')
    triggerDownload(new Blob([res.data]), '仪器导入模板.xlsx')
  } catch (e) {
    ElMessage.error('下载失败')
  }
}

function triggerDownload(blob, filename) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url; a.download = filename
  document.body.appendChild(a); a.click(); a.remove()
  URL.revokeObjectURL(url)
}

// ── 新增合同 ──────────────────────────────────────────────
const createContractVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const WARRANTY_MONTHS_OPTIONS = [1, 2, 3, 6, 9, 12, 18, 24, 36]
const emptyForm = () => ({
  customerId: null, contractType: 'AMC', templateId: null,
  startDate: '', endDate: '',
  amount: null, reportCycle: 'QUARTERLY',
  signedDate: '', paymentTerms: '', remark: '',
  warrantyMonths: 6,
})
const form = ref(emptyForm())
const templates = ref([])
const filteredTemplates = computed(() => templates.value.filter(t => t.contractType === form.value.contractType))
const rules = computed(() => ({
  contractType: [{ required: true, message: '请选择合同类型', trigger: 'change' }],
  amount:       [{ required: true, message: '请输入合同金额', trigger: 'blur' }],
  ...(form.value.contractType === 'AMC' ? {
    startDate: [{ required: true, message: '请选开始日期', trigger: 'change' }],
    endDate:   [{ required: true, message: '请选结束日期', trigger: 'change' }],
  } : {}),
  ...(form.value.contractType === 'REPAIR' ? {
    warrantyMonths: [{ required: true, message: '请选择维修质保期', trigger: 'change' }],
  } : {}),
}))

async function loadTemplates() {
  try {
    templates.value = await http.get('/contract-templates')
  } catch (_) { templates.value = [] }
}
function openCreateContract() {
  form.value = emptyForm()
  form.value.customerId = Number(route.params.id)
  createContractVisible.value = true
  if (!templates.value.length) loadTemplates()
}
function onContractTypeChange() {
  form.value.templateId = null
  if (form.value.contractType !== 'AMC') {
    form.value.startDate = ''
    form.value.endDate = ''
  }
}
function onTemplateChange(id) {
  if (!id) return
  const t = templates.value.find(x => x.id === id)
  if (!t) return
  if (t.paymentTermsDefault && !form.value.paymentTerms) form.value.paymentTerms = t.paymentTermsDefault
  if (t.description && !form.value.remark) form.value.remark = '（模板：' + t.name + '）\n' + (t.description || '')
}
async function submitContract() {
  await formRef.value.validate()
  if (form.value.startDate && form.value.endDate && form.value.endDate <= form.value.startDate) {
    ElMessage.error('结束日期必须晚于开始日期'); return
  }
  submitting.value = true
  try {
    const id = await http.post('/contracts', form.value)
    ElMessage.success('合同已创建（草稿状态）')
    createContractVisible.value = false
    await loadContracts()
    router.push(`/contracts/${id}`)
  } finally { submitting.value = false }
}

const drafting = ref(false)
async function downloadDraft() {
  if (!form.value.contractType) {
    ElMessage.warning('请先选择合同类型'); return
  }
  drafting.value = true
  try {
    const res = await httpPostBlob('/contracts/draft-docx', form.value)
    const cn = customer.value?.shortName || customer.value?.name || '合同'
    const url = URL.createObjectURL(res.data)
    const a = document.createElement('a')
    a.href = url; a.download = `${cn}-初稿.docx`
    document.body.appendChild(a); a.click(); a.remove()
    URL.revokeObjectURL(url)
  } catch (e) {
    ElMessage.error('生成失败：' + (e?.message || '未知错误'))
  } finally { drafting.value = false }
}

// ── 站点 CRUD ────────────────────────────────────────────
const siteDialogVisible = ref(false)
const siteSubmitting = ref(false)
const siteFormRef = ref(null)
const siteEditing = ref(null)  // null = 新建，否则是被编辑的 site 对象
const emptySiteForm = () => ({ name: '', code: '', address: '', floor: '', accessNote: '' })
const siteForm = ref(emptySiteForm())
const siteRules = {
  name: [{ required: true, message: '请输入站点名称', trigger: 'blur' }],
}
function openCreateSite() {
  siteEditing.value = null
  siteForm.value = emptySiteForm()
  siteDialogVisible.value = true
}
function openEditSite(row) {
  siteEditing.value = row
  siteForm.value = {
    name: row.name || '', code: row.code || '', address: row.address || '',
    floor: row.floor || '', accessNote: row.accessNote || '',
  }
  siteDialogVisible.value = true
}
async function submitSite() {
  await siteFormRef.value.validate()
  siteSubmitting.value = true
  try {
    const cid = route.params.id
    if (siteEditing.value) {
      await http.put(`/customers/${cid}/sites/${siteEditing.value.id}`, siteForm.value)
      ElMessage.success('已保存')
    } else {
      await http.post(`/customers/${cid}/sites`, siteForm.value)
      ElMessage.success('站点已创建')
    }
    siteDialogVisible.value = false
    await loadSites()
  } finally { siteSubmitting.value = false }
}
async function removeSite(row) {
  try {
    await ElMessageBox.confirm(`确定删除站点「${row.name}」？`, '确认', { type: 'warning' })
  } catch (_) { return }
  try {
    await http.delete(`/customers/${route.params.id}/sites/${row.id}`)
    ElMessage.success('已删除')
    await loadSites()
  } catch (e) {
    // 后端会抛 BizException 提示"还有仪器挂在此站点"，http 拦截器已经弹 ElMessage 了
  }
}

// ── 联系人 CRUD ──────────────────────────────────────────
const contactDialogVisible = ref(false)
const contactSubmitting = ref(false)
const contactFormRef = ref(null)
const contactEditing = ref(null)
const emptyContactForm = () => ({
  name: '', position: '', phone: '', phone2: '', email: '',
  isPrimary: 0, canApprove: 0,
})
const contactForm = ref(emptyContactForm())
const contactRules = {
  name: [{ required: true, message: '请输入联系人姓名', trigger: 'blur' }],
  phone: [{ required: true, message: '请输入联系人电话', trigger: 'blur' }],
}
function openCreateContact() {
  contactEditing.value = null
  contactForm.value = emptyContactForm()
  contactDialogVisible.value = true
}
function openEditContact(row) {
  contactEditing.value = row
  contactForm.value = {
    name: row.name || '',
    position: row.position || '',
    phone: row.phone || '',
    phone2: row.phone2 || '',
    email: row.email || '',
    isPrimary: row.isPrimary === 1 ? 1 : 0,
    canApprove: row.canApprove === 1 ? 1 : 0,
  }
  contactDialogVisible.value = true
}
async function submitContact() {
  await contactFormRef.value.validate()
  contactSubmitting.value = true
  try {
    const cid = route.params.id
    if (contactEditing.value) {
      await http.put(`/customers/${cid}/contacts/${contactEditing.value.id}`, contactForm.value)
      ElMessage.success('已保存')
    } else {
      await http.post(`/customers/${cid}/contacts`, contactForm.value)
      ElMessage.success('联系人已创建')
    }
    contactDialogVisible.value = false
    await loadContacts()
  } finally { contactSubmitting.value = false }
}
async function setPrimaryContact(row) {
  await http.post(`/customers/${route.params.id}/contacts/${row.id}/primary`)
  ElMessage.success('已设为主要联系人')
  await loadContacts()
}
async function removeContact(row) {
  try {
    await ElMessageBox.confirm(`确定删除联系人「${row.name}」？`, '确认', { type: 'warning' })
  } catch (_) { return }
  await http.delete(`/customers/${route.params.id}/contacts/${row.id}`)
  ElMessage.success('已删除')
  await loadContacts()
}

// ── 报修（客户+仪器都已锁定） ────────────────────────────
const repairVisible = ref(false)
const repairSubmitting = ref(false)
const repairFormRef = ref(null)
const repairInstrument = ref(null)
const repairCoverage = ref(null)
const repair = ref({ faultDesc: '', priority: 'NORMAL', isFree: 0, contractId: null, remark: '' })
const repairRules = {
  faultDesc: [{ required: true, message: '请描述故障现象', trigger: 'blur' }],
}
async function openRepair(row) {
  repairInstrument.value = row
  repair.value = { faultDesc: '', priority: 'NORMAL', isFree: 0, contractId: null, remark: '' }
  repairCoverage.value = null
  repairVisible.value = true
  try {
    const cov = await http.get('/coverage/check', { params: { instrumentId: row.id } })
    repairCoverage.value = cov
    if (cov.covered) {
      repair.value.contractId = cov.contractId
      repair.value.isFree = 1
    }
  } catch (_) { repairCoverage.value = null }
}
async function submitRepair() {
  await repairFormRef.value.validate()
  repairSubmitting.value = true
  try {
    const id = await http.post('/tasks', {
      taskType: 'REPAIR',
      source: 'STAFF',
      customerId: Number(route.params.id),
      instrumentId: repairInstrument.value.id,
      faultDesc: repair.value.faultDesc,
      priority: repair.value.priority,
      isFree: repair.value.isFree,
      contractId: repair.value.contractId,
      remark: repair.value.remark,
    })
    ElMessage.success(`已创建报修 #${id}`)
    repairVisible.value = false
    router.push(`/tasks/${id}`)
  } finally { repairSubmitting.value = false }
}
</script>

<style scoped>
.coverage-hint {
  font-size: 12px;
  padding: 6px 10px;
  border-radius: 4px;
}

.customer-instruments-toolbar {
  justify-content: flex-end;
}

.customer-instruments-toolbar .spacer {
  flex: 1;
}

.customer-instrument-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  width: 100%;
}

.customer-instrument-actions :deep(.el-button) {
  margin-left: 0;
}

.customer-instrument-actions :deep(.el-button.is-link) {
  padding-left: 0;
  padding-right: 0;
}

:deep(.customer-instrument-actions-column .cell),
:deep(.customer-instrument-actions-header .cell) {
  display: flex;
  justify-content: flex-end;
  padding-right: 0 !important;
  padding-left: 4px !important;
}
</style>
