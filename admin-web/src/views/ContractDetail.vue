<template>
  <div v-loading="loading">
    <div style="display:flex; align-items:center; gap:12px; margin-bottom:10px">
      <el-button @click="$router.back()">← 返回</el-button>
      <h2 style="margin:0" v-if="c">{{ c.contractNo }}</h2>
    </div>
    <el-card v-if="c">
      <!-- 合同信息 + 编辑 -->
      <div class="section-head">
        <span>合同信息</span>
        <el-button v-if="auth.canManage && c.status !== 'TERMINATED'" size="small" type="primary" @click="openEditContract">
          <el-icon><Edit /></el-icon>编辑合同
        </el-button>
      </div>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="类型">{{ typeLabel(c.contractType) }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="statusTag(c.status)">{{ statusLabel(c.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="报告周期">{{ cycleLabel(c.reportCycle) }}</el-descriptions-item>
        <el-descriptions-item label="起止">{{ c.startDate || '—' }} ~ {{ c.endDate || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="auth.canManage" label="金额">¥ {{ fmtAmount(c.amount) }}</el-descriptions-item>
        <el-descriptions-item label="签订日期">{{ c.signedDate || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="auth.canManage" label="付款条款" :span="2">{{ c.paymentTerms || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="c.contractType === 'REPAIR'" label="维修质保期">{{ c.warrantyMonths != null ? c.warrantyMonths + ' 个月' : '—' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="3">{{ c.remark || '—' }}</el-descriptions-item>
      </el-descriptions>

      <div v-if="isBoss && (c.status === 'DRAFT' || c.status === 'PENDING_APPROVAL')" style="margin-top:16px">
        <el-button type="primary" @click="approve">老板审批 · 激活</el-button>
      </div>
      <div v-else-if="c.status === 'ACTIVE'" style="margin-top:12px; font-size:12px; color:var(--rms-c-text-weak)">
        合同履约中：金额与起止日期不可编辑（如需变更请先终止后重签）；备注、付款条款、报告周期可修改。
      </div>

      <template v-if="auth.canManage">
        <el-divider />
        <h3>合同附件</h3>
        <div style="display:flex; gap:12px; align-items:flex-start; flex-wrap:wrap">
          <el-button :loading="drafting" @click="downloadDraft"><el-icon><Document /></el-icon>下载初稿 Word</el-button>

          <el-upload
            :action="uploadUrl"
            :headers="uploadHeaders"
            :show-file-list="false"
            :before-upload="beforeUpload"
            :on-success="onUploadSuccess"
            :on-error="onUploadError"
            accept="application/pdf">
            <el-button type="primary"><el-icon><UploadFilled /></el-icon>上传已签 PDF</el-button>
          </el-upload>

          <div v-if="c.signedFileUrl" style="display:flex; align-items:center; gap:8px; padding:6px 10px; background:var(--rms-c-active-bg); border-radius:4px">
            <el-icon color="var(--rms-c-success)"><DocumentChecked /></el-icon>
            <span style="font-size:13px">已上传：{{ signedFilename }}</span>
            <el-button size="small" link type="primary" @click="downloadSigned">下载</el-button>
          </div>
          <div v-else style="font-size:13px; color:var(--rms-c-text-weak); align-self:center">尚未上传签字件</div>
        </div>
      </template>

      <el-divider />
      <div class="section-head">
        <span>覆盖仪器 <el-tag size="small" type="info">{{ instruments.length }} 台</el-tag></span>
        <div style="display:flex; gap:8px">
          <el-button size="small" :loading="exporting" @click="doExport"><el-icon><Download /></el-icon>导出Excel</el-button>
          <el-button v-if="auth.canManage && c.status !== 'TERMINATED'" size="small" type="success" @click="importVisible = true"><el-icon><Upload /></el-icon>导入匹配Excel</el-button>
          <el-button v-if="auth.canManage && c.status !== 'TERMINATED'" size="small" type="primary" @click="openAddInstrument">
            <el-icon><Plus /></el-icon>添加仪器
          </el-button>
        </div>
      </div>
      <el-empty v-if="instruments.length === 0" description="该合同暂未绑定仪器" :image-size="60" />
      <el-table v-else :data="instruments" size="small">
        <el-table-column prop="qrCode" label="二维码" width="140" />
        <el-table-column label="品牌/型号" min-width="180">
          <template #default="{row}">
            <div style="font-weight:500">{{ row.brand }} {{ row.model }}</div>
            <div style="font-size:12px; color:var(--rms-c-text-weak)">{{ row.category || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="serialNo" label="序列号" width="140" />
        <el-table-column label="健康度" width="80" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="healthTag(row.healthScore)">{{ row.healthScore ?? '—' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="巡检/PM 频次" width="120" align="center">
          <template #default="{row}">
            {{ row.inspectionFreq ?? '—' }} / {{ row.pmFreq ?? '—' }}
            <div style="font-size:11px; color:var(--rms-c-text-weak)">次每年</div>
          </template>
        </el-table-column>
        <el-table-column label="配件政策" width="110">
          <template #default="{row}">
            <el-tag size="small" :type="partsPolicyTag(row.partsPolicy)">{{ partsPolicyLabel(row.partsPolicy) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="配件限额" width="110" align="right">
          <template #default="{row}">{{ row.partsLimitAmount != null ? ('¥ ' + Number(row.partsLimitAmount).toLocaleString()) : '—' }}</template>
        </el-table-column>
        <el-table-column prop="coverageRemark" label="备注" show-overflow-tooltip />
        <el-table-column label="操作" width="180">
          <template #default="{row}">
            <el-button size="small" link type="primary" @click="$router.push(`/instruments/${row.instrumentId}`)">详情</el-button>
            <el-button v-if="auth.canManage && c.status !== 'TERMINATED'" size="small" link type="warning" @click="openEditCoverage(row)">编辑条款</el-button>
            <el-button v-if="auth.canManage && c.status !== 'TERMINATED'" size="small" link type="danger" @click="removeCoverage(row)">移除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 成本台账 -->
      <el-divider />
      <div class="section-head"><span>成本台账</span></div>
      <template v-if="ledger">
        <el-row :gutter="16" class="kpi-row" style="margin-bottom:16px">
          <el-col :span="4"><el-card><div class="kpi-label">已发生成本</div><div class="kpi-value" style="color:var(--rms-c-danger)">¥{{ formatMoney(ledger.totalCost) }}</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
          <el-col :span="4"><el-card><div class="kpi-label">合同金额</div><div class="kpi-value">{{ formatMoneyMain(ledger.contractAmount) }}</div><div class="kpi-sub">{{ formatMoneySub(ledger.contractAmount) }}</div></el-card></el-col>
          <el-col :span="4"><el-card><div class="kpi-label">预估毛利</div><div class="kpi-value" style="color:var(--rms-c-success)">{{ formatMoneyMain(ledger.grossProfit) }}</div><div class="kpi-sub">{{ formatMoneySub(ledger.grossProfit) }}</div></el-card></el-col>
          <el-col :span="4"><el-card><div class="kpi-label">成本率</div><div class="kpi-value" :style="{color: ledger.costRatio > 80 ? 'var(--rms-c-danger)' : 'var(--rms-c-text)'}">{{ ledger.costRatio?.toFixed(1) || '0' }}%</div><div class="kpi-sub">&nbsp;</div></el-card></el-col>
          <el-col :span="4"><el-card><div class="kpi-label">任务数</div><div class="kpi-value">{{ ledger.taskCount || 0 }}</div><div class="kpi-sub">已完成 {{ ledger.completedTaskCount || 0 }}</div></el-card></el-col>
          <el-col :span="4"><el-card><div class="kpi-label">人工 / 配件 / 费用</div><div class="kpi-value" style="font-size:14px">人工 ¥{{ formatMoney(ledger.laborCost) }}</div><div class="kpi-sub">配件 ¥{{ formatMoney(ledger.partsCostBear) }} / 费用 ¥{{ formatMoney(ledger.expenseCost) }}</div></el-card></el-col>
        </el-row>

        <!-- 按仪器成本排行 -->
        <h4>按仪器成本排行</h4>
        <el-table :data="ledger.byInstrument || []" size="small" style="margin-bottom:16px">
          <el-table-column label="品牌/型号" min-width="180">
            <template #default="{row}">{{ row.brand }} {{ row.model }}</template>
          </el-table-column>
          <el-table-column prop="serialNo" label="序列号" width="140" />
          <el-table-column prop="taskCount" label="任务数" width="80" align="center" />
          <el-table-column prop="repairCount" label="维修" width="70" align="center" />
          <el-table-column label="人工" width="100" align="right">
            <template #default="{row}">¥{{ formatMoney(row.laborCost) }}</template>
          </el-table-column>
          <el-table-column label="配件" width="100" align="right">
            <template #default="{row}">¥{{ formatMoney(row.partsCost) }}</template>
          </el-table-column>
          <el-table-column label="合计" width="110" align="right">
            <template #default="{row}"><strong>¥{{ formatMoney(row.totalCost) }}</strong></template>
          </el-table-column>
        </el-table>

        <!-- 月度趋势 -->
        <h4>月度趋势</h4>
        <div style="height:300px; margin-bottom:16px">
          <v-chart :option="trendChartOption" autoresize style="height:100%; width:100%" />
        </div>

        <!-- 按工程师工时 -->
        <h4>工程师工时</h4>
        <el-table :data="ledger.byEngineer || []" size="small" style="margin-bottom:16px">
          <el-table-column prop="engineerName" label="工程师" width="120" />
          <el-table-column prop="taskCount" label="任务数" width="80" align="center" />
          <el-table-column label="总工时" width="100" align="right">
            <template #default="{row}">{{ row.totalHours?.toFixed(1) || '0' }}h</template>
          </el-table-column>
          <el-table-column label="工时成本" width="110" align="right">
            <template #default="{row}">¥{{ formatMoney(row.laborCost) }}</template>
          </el-table-column>
          <el-table-column label="类型" width="80" align="center">
            <template #default="{row}"><el-tag v-if="row.outsourced" size="small" type="warning">外协</el-tag><el-tag v-else size="small">自有</el-tag></template>
          </el-table-column>
        </el-table>
      </template>
      <el-empty v-else description="暂无成本数据" :image-size="60" />

      <el-divider />
      <h3>关联任务</h3>
      <el-table :data="tasks" size="small">
        <el-table-column prop="taskNo" label="任务号" width="120" />
        <el-table-column prop="taskType" label="类型" width="90" />
        <el-table-column prop="faultDesc" label="描述" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="totalCost" label="成本" width="100" align="right" />
      </el-table>
    </el-card>

    <!-- 编辑合同 -->
    <el-dialog v-model="editContractVisible" title="编辑合同" width="640px">
      <el-form :model="editForm" label-width="100px">
        <el-alert v-if="c?.status === 'ACTIVE'" type="warning" :closable="false" style="margin-bottom:12px">
          合同履约中，仅备注/付款条款/报告周期/签订日期可改；金额和起止日期需先终止后重签。
        </el-alert>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="合同金额">
              <el-input-number v-model="editForm.amount" :min="0" :precision="2" :step="1000" :controls="false" :disabled="c?.status === 'ACTIVE'" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="报告周期">
              <el-select v-model="editForm.reportCycle" style="width:100%">
                <el-option value="MONTHLY" label="月报" />
                <el-option value="QUARTERLY" label="季报" />
                <el-option value="SEMI_ANNUAL" label="半年报" />
                <el-option value="ANNUAL" label="年报" />
                <el-option value="NONE" label="无" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始日期">
              <el-date-picker v-model="editForm.startDate" type="date" value-format="YYYY-MM-DD" :disabled="c?.status === 'ACTIVE'" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束日期">
              <el-date-picker v-model="editForm.endDate" type="date" value-format="YYYY-MM-DD" :disabled="c?.status === 'ACTIVE'" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12" v-if="c?.contractType === 'REPAIR'">
            <el-form-item label="维修质保期">
              <el-select v-model="editForm.warrantyMonths" :disabled="c?.status === 'ACTIVE'" style="width:100%">
                <el-option v-for="m in WARRANTY_MONTHS_OPTIONS" :key="m" :value="m" :label="m + ' 个月'" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="签订日期">
              <el-date-picker v-model="editForm.signedDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="付款条款">
              <el-input v-model="editForm.paymentTerms" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="editForm.remark" type="textarea" :rows="3" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="editContractVisible = false">取消</el-button>
        <el-button type="primary" :loading="editContractSubmitting" @click="saveContract">保存</el-button>
      </template>
    </el-dialog>

    <!-- 添加仪器 -->
    <el-dialog v-model="addInstrumentVisible" title="添加覆盖仪器" width="920px">
      <div class="coverage-picker-toolbar">
        <el-input v-model="instrumentKeyword" clearable placeholder="搜索品牌、型号、名称、序列号" style="width:300px" />
        <el-tag size="small" type="info">可添加 {{ filteredAddableInstruments.length }} 台</el-tag>
        <el-tag v-if="selectedAddInstrumentIds.length" size="small" type="primary">已选 {{ selectedAddInstrumentIds.length }} 台</el-tag>
      </div>
      <el-alert
        v-if="customerInstruments.length && addableInstruments.length === 0"
        type="info"
        :closable="false"
        title="该客户名下的仪器都已在本合同内"
        style="margin-bottom:12px"
      />
      <el-table
        ref="addInstrumentTableRef"
        :data="filteredAddableInstruments"
        size="small"
        row-key="id"
        height="300"
        class="el-table--clickable"
        @selection-change="onAddInstrumentSelectionChange"
        @row-click="toggleAddInstrument"
      >
        <el-table-column type="selection" width="44" />
        <el-table-column label="仪器" min-width="220">
          <template #default="{row}">
            <div style="font-weight:500">{{ instrumentLabel(row) }}</div>
            <div style="font-size:12px; color:var(--rms-c-text-weak)">{{ row.category || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="serialNo" label="序列号" width="150" />
        <el-table-column prop="qrCode" label="二维码" width="140" />
        <el-table-column label="健康度" width="90" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="healthTag(row.healthScore)">{{ row.healthScore ?? '—' }}</el-tag>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有可添加的仪器" :image-size="56" />
        </template>
      </el-table>

      <el-form :model="ciForm" label-width="110px" class="coverage-terms-form">
        <el-divider content-position="left">服务条款</el-divider>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="巡检1次数/年">
              <el-input-number v-model="ciForm.inspectionFreq" :min="0" :max="24" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="巡检1要求">
              <el-input v-model="ciForm.inspectionReq" placeholder="如：外观检查+性能验证" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="巡检2次数/年">
              <el-input-number v-model="ciForm.inspection2Freq" :min="0" :max="24" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="巡检2要求">
              <el-input v-model="ciForm.inspection2Req" placeholder="如：全面深度保养" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="PM次数/年">
              <el-input-number v-model="ciForm.pmFreq" :min="0" :max="12" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="PM要求">
              <el-input v-model="ciForm.pmReq" placeholder="如：更换耗材+校准" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="配件政策">
          <el-select v-model="ciForm.partsPolicy" style="width:100%">
            <el-option value="FULL" label="全包" />
            <el-option value="LIMIT" label="限额" />
            <el-option value="EXCLUDE" label="自费" />
            <el-option value="CONSUMABLE_ONLY" label="仅耗材" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="ciForm.partsPolicy === 'LIMIT'" label="配件限额 ¥">
          <el-input-number v-model="ciForm.partsLimitAmount" :min="0" :precision="2" :step="100" :controls="false" style="width:100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="ciForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addInstrumentVisible = false">取消</el-button>
        <el-button type="primary" :loading="ciSubmitting" :disabled="selectedAddInstrumentIds.length === 0" @click="addSelectedInstruments">
          添加 {{ selectedAddInstrumentIds.length }} 台
        </el-button>
      </template>
    </el-dialog>

    <!-- 编辑条款 -->
    <el-dialog v-model="editCoverageVisible" :title="`编辑条款 · ${editCoverageTarget?.brand || ''} ${editCoverageTarget?.model || ''}`" width="680px">
      <el-form :model="ciForm" label-width="110px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="巡检1次数/年">
              <el-input-number v-model="ciForm.inspectionFreq" :min="0" :max="24" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="巡检1要求">
              <el-input v-model="ciForm.inspectionReq" placeholder="如：外观检查+性能验证" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="巡检2次数/年">
              <el-input-number v-model="ciForm.inspection2Freq" :min="0" :max="24" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="巡检2要求">
              <el-input v-model="ciForm.inspection2Req" placeholder="如：全面深度保养" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="PM次数/年">
              <el-input-number v-model="ciForm.pmFreq" :min="0" :max="12" :controls="false" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="PM要求">
              <el-input v-model="ciForm.pmReq" placeholder="如：更换耗材+校准" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="配件政策">
          <el-select v-model="ciForm.partsPolicy" style="width:100%">
            <el-option value="FULL" label="全包" />
            <el-option value="LIMIT" label="限额" />
            <el-option value="EXCLUDE" label="自费" />
            <el-option value="CONSUMABLE_ONLY" label="仅耗材" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="ciForm.partsPolicy === 'LIMIT'" label="配件限额 ¥">
          <el-input-number v-model="ciForm.partsLimitAmount" :min="0" :precision="2" :step="100" :controls="false" style="width:100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="ciForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editCoverageVisible = false">取消</el-button>
        <el-button type="primary" :loading="ciSubmitting" @click="saveCoverage">保存</el-button>
      </template>
    </el-dialog>

    <!-- 导入仪器弹窗 -->
    <el-dialog v-model="importVisible" title="导入覆盖仪器" width="520px" @close="importResult = null">
      <div style="margin-bottom:16px">
        <el-button size="small" @click="downloadImportTemplate"><el-icon><Download /></el-icon>下载导入模板</el-button>
        <span style="font-size:12px; color:var(--rms-c-text-weak); margin-left:8px">按模板填写或直接上传导出的Excel</span>
      </div>
      <div style="border:2px dashed var(--rms-c-border); border-radius:8px; padding:32px; text-align:center; cursor:pointer; transition:border-color .2s"
           @click="$refs.importFileInput.click()"
           @dragover.prevent="e => e.currentTarget.style.borderColor='var(--el-color-primary)'"
           @dragleave="e => e.currentTarget.style.borderColor='var(--rms-c-border)'"
           @drop.prevent="handleImportDrop">
        <el-icon style="font-size:40px; color:var(--rms-c-text-placeholder)"><UploadFilled /></el-icon>
        <div style="margin-top:8px; color:var(--rms-c-text-sub)">拖拽 .xlsx 文件到此处，或<em style="color:var(--el-color-primary)">点击选择</em></div>
        <div v-if="importFileName" style="margin-top:8px; color:var(--el-color-primary); font-size:13px">已选：{{ importFileName }}</div>
      </div>
      <input ref="importFileInput" type="file" accept=".xlsx" style="display:none" @change="onImportFilePicked" />
      <div style="margin-top:12px">
        <el-button type="primary" :loading="importUploading" :disabled="!importFileName" @click="doImport">
          <el-icon><Upload /></el-icon>开始导入
        </el-button>
      </div>
      <div v-if="importResult" style="margin-top:16px">
        <el-alert v-if="importResult.errors.length === 0" type="success" :closable="false"
          :title="'成功添加 ' + importResult.added + ' 台仪器' + (importResult.skipped > 0 ? '，跳过 ' + importResult.skipped + ' 台（已存在）' : '')" />
        <el-alert v-else type="warning" :closable="false"
          :title="'成功 ' + importResult.added + ' 台，失败 ' + importResult.errors.length + ' 条'">
          <div style="max-height:200px; overflow-y:auto; font-size:12px; margin-top:8px">
            <div v-for="(e, i) in importResult.errors" :key="i" style="color:var(--rms-c-warning); margin-bottom:4px">{{ e }}</div>
          </div>
        </el-alert>
      </div>
      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup>
import { ref, computed, onMounted, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Document, UploadFilled, DocumentChecked, Edit, Plus, Upload, Download } from '@element-plus/icons-vue'
import http, { httpGetBlob } from '../api/http'
import { useAuthStore } from '../stores/auth'
import { contractTypeLabel, contractStatusLabel, contractStatusType } from '../constants/status'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { BarChart } from 'echarts/charts'
import { TitleComponent, TooltipComponent, LegendComponent, GridComponent } from 'echarts/components'
import VChart from 'vue-echarts'

use([CanvasRenderer, BarChart, TitleComponent, TooltipComponent, LegendComponent, GridComponent])

const route = useRoute()
const auth = useAuthStore()
const isBoss = computed(() => (auth.user?.roles || []).includes('BOSS'))
const c = ref(null); const tasks = ref([]); const instruments = ref([]); const loading = ref(false); const ledger = ref(null)
const customerInstruments = ref([])

const WARRANTY_MONTHS_OPTIONS = [1, 2, 3, 6, 9, 12, 18, 24, 36]
const typeLabel = contractTypeLabel
const cycleLabel = v => ({ MONTHLY: '月报', QUARTERLY: '季报', SEMI_ANNUAL: '半年报', ANNUAL: '年报', NONE: '无' }[v] || v || '—')
const statusLabel = contractStatusLabel
const statusTag = contractStatusType
const fmtAmount = a => a == null ? '—' : Number(a).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const healthTag = v => v == null ? 'info' : (v >= 80 ? 'success' : v >= 60 ? 'warning' : 'danger')
const partsPolicyLabel = p => ({ FULL: '全包', LIMIT: '限额', EXCLUDE: '自费', CONSUMABLE_ONLY: '仅耗材' }[p] || p || '—')
const formatMoney = v => v == null ? '0.00' : Number(v).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const formatMoneyMain = v => {
  const n = Number(v || 0)
  return Math.abs(n) >= 10000 ? `¥${(n / 10000).toFixed(2)} 万` : `¥${formatMoney(n)}`
}
const formatMoneySub = v => {
  const n = Number(v || 0)
  return Math.abs(n) >= 10000 ? `¥${formatMoney(n)}` : '\u00a0'
}
const partsPolicyTag = p => ({ FULL: 'success', LIMIT: 'warning', EXCLUDE: 'danger', CONSUMABLE_ONLY: 'info' }[p] || '')

const trendChartOption = computed(() => {
  const data = ledger.value?.monthlyTrend || []
  if (!data.length) return {}
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['人工', '配件', '费用'], bottom: 0 },
    grid: { left: 60, right: 20, top: 10, bottom: 40 },
    xAxis: { type: 'category', data: data.map(d => d.month) },
    yAxis: { type: 'value', axisLabel: { formatter: v => (v / 10000).toFixed(0) + '万' } },
    series: [
      { name: '人工', type: 'bar', stack: 'cost', data: data.map(d => Number(d.laborCost || 0)) },
      { name: '配件', type: 'bar', stack: 'cost', data: data.map(d => Number(d.partsCost || 0)) },
      { name: '费用', type: 'bar', stack: 'cost', data: data.map(d => Number(d.expenseCost || 0)) },
    ],
  }
})

const uploadUrl = computed(() => `/api/contracts/${route.params.id}/upload-signed`)
const uploadHeaders = computed(() => auth.token ? { Authorization: `Bearer ${auth.token}` } : {})
const signedFilename = computed(() => {
  if (!c.value?.signedFileUrl) return ''
  const parts = c.value.signedFileUrl.split('/')
  return parts[parts.length - 1]
})

const load = async () => {
  loading.value = true
  try {
    c.value = await http.get(`/contracts/${route.params.id}`)
    instruments.value = await http.get(`/contracts/${route.params.id}/instruments`)
    ledger.value = await http.get(`/contracts/${route.params.id}/ledger`).catch(() => null)
    const t = await http.get('/tasks', { params: { size: 50 } })
    tasks.value = t.list.filter(x => x.contractId === Number(route.params.id))
  } finally { loading.value = false }
}
const approve = async () => {
  await http.post(`/contracts/${c.value.id}/approve`, {})
  ElMessage.success('合同已激活')
  load()
}

// ── 编辑合同 ───────────────────────────────────────────────
const editContractVisible = ref(false)
const editContractSubmitting = ref(false)
const editForm = ref({})
function openEditContract() {
  editForm.value = {
    amount: c.value.amount, reportCycle: c.value.reportCycle,
    startDate: c.value.startDate, endDate: c.value.endDate,
    warrantyMonths: c.value.warrantyMonths, signedDate: c.value.signedDate,
    paymentTerms: c.value.paymentTerms, remark: c.value.remark,
  }
  editContractVisible.value = true
}
async function saveContract() {
  if (editForm.value.startDate && editForm.value.endDate && editForm.value.endDate <= editForm.value.startDate) {
    ElMessage.error('结束日期必须晚于开始日期'); return
  }
  editContractSubmitting.value = true
  try {
    await http.put(`/contracts/${c.value.id}`, editForm.value)
    ElMessage.success('已保存')
    editContractVisible.value = false
    await load()
  } finally { editContractSubmitting.value = false }
}

// ── 覆盖仪器：增/改/删 ─────────────────────────────────────
const addInstrumentVisible = ref(false)
const editCoverageVisible = ref(false)
const editCoverageTarget = ref(null)
const ciSubmitting = ref(false)
const addInstrumentTableRef = ref(null)
const selectedAddInstrumentIds = ref([])
const instrumentKeyword = ref('')
const emptyCi = () => ({
  instrumentId: null, instrumentName: '', brand: '', model: '', serialNo: '',
  inspectionFreq: 2, inspectionReq: '', inspection2Freq: 0, inspection2Req: '',
  pmFreq: 1, pmReq: '', partsPolicy: 'FULL', partsLimitAmount: null, remark: ''
})
const ciForm = ref(emptyCi())
const addableInstruments = computed(() => {
  const covered = new Set(instruments.value.map(x => x.instrumentId))
  return customerInstruments.value.filter(i => i.status !== 0 && !covered.has(i.id))
})
const filteredAddableInstruments = computed(() => {
  const kw = instrumentKeyword.value.trim().toLowerCase()
  if (!kw) return addableInstruments.value
  return addableInstruments.value.filter(i => instrumentSearchText(i).includes(kw))
})

async function openAddInstrument() {
  ciForm.value = emptyCi()
  selectedAddInstrumentIds.value = []
  instrumentKeyword.value = ''
  addInstrumentVisible.value = true
  if (!customerInstruments.value.length && c.value?.customerId) {
    try { customerInstruments.value = await http.get(`/customers/${c.value.customerId}/instruments`) } catch (_) {}
  }
  await nextTick()
  addInstrumentTableRef.value?.clearSelection()
}

function instrumentLabel(row) {
  const name = row.instrumentName || row.name || ''
  const brandModel = `${row.brand || ''} ${row.model || ''}`.trim()
  return [name, brandModel].filter(Boolean).join(' · ') || '未命名仪器'
}

function instrumentSearchText(row) {
  return [
    row.instrumentName, row.name, row.brand, row.model,
    row.serialNo, row.qrCode, row.category, row.assetNo,
  ].filter(Boolean).join(' ').toLowerCase()
}

function onAddInstrumentSelectionChange(rows) {
  selectedAddInstrumentIds.value = rows.map(r => r.id)
}

function toggleAddInstrument(row, _column, event) {
  if (event?.target?.closest?.('.el-checkbox')) return
  addInstrumentTableRef.value?.toggleRowSelection(row)
}

async function addSelectedInstruments() {
  if (selectedAddInstrumentIds.value.length === 0) {
    ElMessage.warning('请选择仪器')
    return
  }
  ciSubmitting.value = true
  try {
    const payload = {
      instrumentIds: selectedAddInstrumentIds.value,
      inspectionFreq: ciForm.value.inspectionFreq,
      inspectionReq: ciForm.value.inspectionReq,
      inspection2Freq: ciForm.value.inspection2Freq,
      inspection2Req: ciForm.value.inspection2Req,
      pmFreq: ciForm.value.pmFreq,
      pmReq: ciForm.value.pmReq,
      partsPolicy: ciForm.value.partsPolicy,
      partsLimitAmount: ciForm.value.partsLimitAmount,
      remark: ciForm.value.remark,
    }
    const d = await http.post(`/contracts/${c.value.id}/instruments/batch`, payload)
    ElMessage.success(`已添加 ${d.added} 台${d.skipped ? `，跳过 ${d.skipped} 台已存在` : ''}`)
    addInstrumentVisible.value = false
    instruments.value = await http.get(`/contracts/${c.value.id}/instruments`)
  } finally { ciSubmitting.value = false }
}

// ── 导入导出 Excel ────────────────────────────────────────
const exporting = ref(false)
const importVisible = ref(false)
const importResult = ref(null)
const importFileName = ref('')
const importFileRaw = ref(null)
const importUploading = ref(false)
const importFileInput = ref(null)

async function doExport() {
  exporting.value = true
  try {
    const res = await httpGetBlob(`/contracts/${route.params.id}/instruments/export`)
    const blob = new Blob([res.data], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
    const name = (c.value?.contractNo || '合同') + '-覆盖仪器.xlsx'
    triggerDownload(blob, name)
  } catch (e) {
    ElMessage.error('导出失败：' + (e?.message || '未知错误'))
  } finally { exporting.value = false }
}

function handleImportDrop(e) {
  const file = e.dataTransfer?.files?.[0]
  if (file) setImportFile(file)
}

function onImportFilePicked(e) {
  const file = e.target.files?.[0]
  if (file) setImportFile(file)
  e.target.value = ''
}

function setImportFile(file) {
  if (!file.name.endsWith('.xlsx')) { ElMessage.error('仅支持 .xlsx 格式'); return }
  if (file.size > 5 * 1024 * 1024) { ElMessage.error('文件不能超过 5MB'); return }
  importFileName.value = file.name
  importFileRaw.value = file
  importResult.value = null
}

async function doImport() {
  if (!importFileRaw.value) return
  importUploading.value = true
  importResult.value = null
  try {
    const fd = new FormData()
    fd.append('file', importFileRaw.value)
    const d = await http.post(`/contracts/${route.params.id}/instruments/import`, fd)
    importResult.value = d
    if (d.errors.length === 0) {
      ElMessage.success(`成功添加 ${d.added} 台仪器`)
      load()
    }
  } catch (e) {
    ElMessage.error('导入失败：' + (e?.response?.data?.msg || e?.message || '网络错误'))
  } finally { importUploading.value = false }
}

async function downloadImportTemplate() {
  try {
    const res = await httpGetBlob(`/contracts/${route.params.id}/instruments/import-template`)
    triggerDownload(new Blob([res.data]), '覆盖仪器导入模板.xlsx')
  } catch (e) { ElMessage.error('下载失败') }
}

function triggerDownload(blob, filename) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url; a.download = filename
  document.body.appendChild(a); a.click(); a.remove()
  URL.revokeObjectURL(url)
}

function openEditCoverage(row) {
  editCoverageTarget.value = row
  ciForm.value = {
    inspectionFreq: row.inspectionFreq,
    inspectionReq: row.inspectionReq || '',
    inspection2Freq: row.inspection2Freq || 0,
    inspection2Req: row.inspection2Req || '',
    pmFreq: row.pmFreq,
    pmReq: row.pmReq || '',
    partsPolicy: row.partsPolicy,
    partsLimitAmount: row.partsLimitAmount,
    remark: row.coverageRemark,
  }
  editCoverageVisible.value = true
}
async function saveCoverage() {
  ciSubmitting.value = true
  try {
    await http.put(`/contracts/${c.value.id}/instruments/${editCoverageTarget.value.coverageId}`, ciForm.value)
    ElMessage.success('已保存')
    editCoverageVisible.value = false
    instruments.value = await http.get(`/contracts/${c.value.id}/instruments`)
  } finally { ciSubmitting.value = false }
}
async function removeCoverage(row) {
  try {
    await ElMessageBox.confirm(`确定从本合同中移除 ${row.brand} ${row.model}？历史任务不受影响。`, '确认', { type: 'warning' })
  } catch (_) { return }
  await http.delete(`/contracts/${c.value.id}/instruments/${row.coverageId}`)
  ElMessage.success('已移除')
  instruments.value = await http.get(`/contracts/${c.value.id}/instruments`)
}

// ── 上传 PDF（走 el-upload 原生 multipart） ──────────────
function beforeUpload(file) {
  if (file.type !== 'application/pdf') { ElMessage.error('仅支持 PDF'); return false }
  if (file.size > 20 * 1024 * 1024) { ElMessage.error('文件不能超过 20MB'); return false }
  return true
}
function onUploadSuccess(res) {
  if (res && res.code === 0) {
    ElMessage.success('上传成功')
    load()
  } else {
    ElMessage.error(res?.msg || '上传失败')
  }
}
function onUploadError() { ElMessage.error('上传失败：网络或服务异常') }

async function downloadSigned() {
  if (!c.value?.signedFileUrl) return
  const fname = signedFilename.value
  const res = await httpGetBlob(c.value.signedFileUrl)
  triggerDownload(res.data, fname)
}

const drafting = ref(false)
async function downloadDraft() {
  if (!c.value) return
  drafting.value = true
  try {
    const res = await httpGetBlob(`/contracts/${c.value.id}/draft-docx`)
    triggerDownload(res.data, `${c.value.contractNo}-draft.docx`)
  } catch (e) {
    ElMessage.error('生成失败：' + (e?.message || '未知错误'))
  } finally { drafting.value = false }
}

onMounted(load)
</script>

<style scoped>
.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 16px 0 10px;
  font-size: var(--rms-font-lg);
  font-weight: var(--rms-fw-bold);
  color: var(--rms-c-text);
}
.section-head .el-button { font-weight: var(--rms-fw-medium); }
.coverage-picker-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}
.coverage-terms-form {
  margin-top: 4px;
}
</style>
