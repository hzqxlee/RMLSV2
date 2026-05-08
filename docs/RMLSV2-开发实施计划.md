# RMSV2 开发实施计划

> **用途**：本文档是开发的唯一参考。每个阶段的改动精确到表/列/API/前端组件级别。开发时对照本文档逐项实施，避免跑偏。
>
> **前提**：已阅读 `docs/modules/` 下 15 份模块规格文档（理想态）和 `DEV_STATUS.md`（现状快照）。

---

## 目录

- [阶段一：维保计划引擎（核心驱动力）](#阶段一维保计划引擎)
- [阶段二：成本透明化](#阶段二成本透明化)
- [阶段三：管理者工作台](#阶段三管理者工作台)
- [阶段四：任务域补全](#阶段四任务域补全)
- [阶段五：服务计划高级功能](#阶段五服务计划高级功能)
- [阶段六：库存 + 财务补全](#阶段六库存--财务补全)
- [阶段七：AI + 知识库](#阶段七ai--知识库)
- [阶段八：数据隔离 + 体验优化](#阶段八数据隔离--体验优化)
- [通用约定](#通用约定)

---

## 通用约定

### 代码风格

- **后端**：`controller/service/mapper/entity/dto` 五件套，MyBatis-Plus CRUD，统一 `R<T>` 响应
- **前端**：每个视图独立 `ref()` 状态，`onMounted` 调 API，`computed` 算 KPI，无领域 Store
- **数据库**：Flyway 递增迁移（当前最新 V19），H2/MySQL 双兼容，不用 MySQL-only 语法
- **鉴权**：`@RequireRole` 注解，`AuthContext.currentUser()` 获取当前用户
- **状态字段**：`VARCHAR(20)` 英文枚举，不存中文不存数字

### 文件定位

| 类型 | 路径 |
|---|---|
| Flyway 迁移 | `backend/src/main/resources/db/migration/V{N}__{desc}.sql` |
| Entity | `backend/src/main/java/com/rms/{domain}/entity/{Name}.java` |
| Mapper | `backend/src/main/java/com/rms/{domain}/mapper/{Name}Mapper.java` |
| Service | `backend/src/main/java/com/rms/{domain}/service/{Name}Service.java` |
| Controller | `backend/src/main/java/com/rms/{domain}/controller/{Name}Controller.java` |
| 前端视图 | `admin-web/src/views/{Name}.vue` |
| 常量 | `admin-web/src/constants/status.js` |
| 手机端页面 | `mobile/src/pages/{path}/index.vue` |

### 手机端架构

**现状**：10 个页面，27 个 API 端点，Vue 3 + Pinia + uni-app。任务列表、任务详情、签到、费用、配件、签名、拍照已基本可用。

**缺失概览**：

| 功能域 | 缺失项 | 优先级 |
|---|---|---|
| 导航 | 无 tabBar，纯栈导航 | P1 |
| 计划 | 无我的计划页 | P0 |
| 签到 | 现有只有简单 timer，缺 DEPART/ARRIVE/LEAVE 等完整打卡流 | P0 |
| GPS | 无实时位置上报，无 GPS 精度记录 | P0 |
| 诊断 | 无结构化诊断填写页 | P1 |
| 工作日志 | 无工作日志（图文/视频/语音） | P1 |
| 报销 | 有基础报销，缺发票 OCR、报销历史 | P1 |
| 客户详情 | 点击客户只弹 toast，无详情页 | P1 |
| 知识库详情 | 点击只弹 alert，无独立页 | P2 |
| 位置上报 | 无后台定时 GPS 上报 | P1 |
| 离线缓存 | 无离线支持 | P2 |

**页面清单（开发完成后）**：

| 页面 | 路径 | 说明 |
|---|---|---|
| 登录 | `pages/login/index` | 已有 |
| 首页/任务列表 | `pages/index/index` | 已有，需加 tabBar |
| 任务详情 | `pages/task/detail` | 已有，需大幅增强签到/日志/诊断 |
| 我的计划 | `pages/plan/index` | **新建** |
| 老板台 | `pages/boss/board` | 已有 |
| 审批中心 | `pages/boss/approvals` | 已有 |
| 申请采购 | `pages/procurement/create` | 已有 |
| 我的 | `pages/profile/index` | 已有 |
| 客户列表 | `pages/customer/list` | 已有 |
| 客户详情 | `pages/customer/detail` | **新建** |
| 知识库列表 | `pages/knowledge/list` | 已有 |
| 知识库详情 | `pages/knowledge/detail` | **新建** |
| AI 问诊 | `pages/ai/diagnose` | 已有 |
| 我的报销 | `pages/expense/list` | **新建** |
| 报销详情 | `pages/expense/detail` | **新建** |

**TabBar 配置**（`pages.json` 新增）：
- 首页（任务列表）— 图标 Home
- 我的计划 — 图标 Calendar
- 我的 — 图标 User

### Flyway 迁移编号

V19 已创建（`V19__task_state_machine_extend.sql`），建了 4 张表（task_quotation, task_acceptance, task_worklog, task_diagnosis）但 Java Entity 未建。后续迁移从 V20 开始。

---

## 阶段一：维保计划引擎

### 1.1 现状分析

**已有**：
- `service_plan` 表（V3 创建），字段：id, contract_id, instrument_id, plan_type, sequence_in_year, planned_date, status, task_id, scheduled_engineer_id, created_at
- `ContractService.generatePlansForContract()` — 合同审批时自动铺排，按比例分配日期
- `ContractService.insertSpreadPlans()` — 日期均分算法，PM 避让巡检 ±3 天
- `ServicePlanController` — 只有 `GET /service-plans`（只读）
- `Calendar.vue` — 只读月历，显示计划但不能操作

**缺失**：
- 计划没有执行窗口概念（±15 天）
- 计划不能一键生成任务（`task_id` 永远是 null）
- 计划没有状态流转（永远是 PENDING）
- 没有工程师分配
- 日历不能操作
- 手机端没有计划视图

### 1.2 数据库改动（V20）

```sql
-- V20: 服务计划引擎增强

-- 1. service_plan 增加字段
ALTER TABLE service_plan ADD COLUMN IF NOT EXISTS execution_window_start DATE;
ALTER TABLE service_plan ADD COLUMN IF NOT EXISTS execution_window_end DATE;
ALTER TABLE service_plan ADD COLUMN IF NOT EXISTS skip_reason VARCHAR(500);
ALTER TABLE service_plan ADD COLUMN IF NOT EXISTS actual_date DATE;
ALTER TABLE service_plan ADD COLUMN IF NOT EXISTS updated_at DATETIME;

-- 2. 回填现有数据的窗口（±15 天）
UPDATE service_plan SET
  execution_window_start = DATEADD('DAY', -15, planned_date),
  execution_window_end = DATEADD('DAY', 15, planned_date)
WHERE execution_window_start IS NULL;

-- 3. 增加索引
CREATE INDEX IF NOT EXISTS idx_plan_engineer ON service_plan(scheduled_engineer_id, planned_date);
CREATE INDEX IF NOT EXISTS idx_plan_window ON service_plan(execution_window_start, execution_window_end, status);
```

### 1.3 Entity 改动

**文件**：`backend/src/main/java/com/rms/plan/entity/ServicePlan.java`

新增字段：
```java
private LocalDate executionWindowStart;  // 计划日期 - 15天
private LocalDate executionWindowEnd;    // 计划日期 + 15天
private String skipReason;
private LocalDate actualDate;            // 实际执行日期
private LocalDateTime updatedAt;
```

### 1.4 新建 ServicePlanService

**文件**：`backend/src/main/java/com/rms/plan/service/ServicePlanService.java`

方法清单：

| 方法 | 签名 | 逻辑 |
|---|---|---|
| `list` | `list(from, to, status, engineerId, contractId, page, size)` → `PageResult<PlanVO>` | 带丰富过滤的分页查询，VO 含 customerName/instrumentLabel/contractNo/engineerName |
| `assignEngineer` | `assignEngineer(planId, engineerId)` | 校验 plan.status == PENDING，设置 scheduled_engineer_id |
| `generateTask` | `generateTask(planId)` → `Long taskId` | **核心方法**，详见下方 |
| `batchGenerateTasks` | `batchGenerateTasks(planIds)` → `List<Long> taskIds` | 循环调用 generateTask，跳过非 PENDING 的 |
| `skipPlan` | `skipPlan(planId, reason)` | 校验 status == PENDING，设 status=SKIPPED + skipReason |
| `reschedulePlan` | `reschedulePlan(planId, newDate)` | 校验 newDate 在 [execution_window_start, execution_window_end] 内，更新 planned_date |
| `markDone` | `markDone(planId, taskId)` | 设 status=DONE + task_id + actual_date |
| `getUpcomingByEngineer` | `getUpcomingByEngineer(engineerId, days)` → `List<PlanVO>` | 查未来 N 天该工程师的计划（status IN PENDING,SCHEDULED） |

**`generateTask(planId)` 核心逻辑**：

```java
@Transactional
public Long generateTask(Long planId) {
    // 1. 查 plan，校验 status == PENDING
    ServicePlan plan = servicePlanMapper.selectById(planId);
    if (!"PENDING".equals(plan.getStatus())) {
        throw BizException.of(400, "只能从 PENDING 状态生成任务");
    }

    // 2. 查 contract_instrument 获取服务条款
    ContractInstrument ci = contractInstrumentMapper.selectOne(
        new LambdaQueryWrapper<ContractInstrument>()
            .eq(ContractInstrument::getContractId, plan.getContractId())
            .eq(ContractInstrument::getInstrumentId, plan.getInstrumentId()));

    // 3. 查 contract 获取 customerId
    Contract contract = contractMapper.selectById(plan.getContractId());

    // 4. 创建 ServiceTask
    ServiceTask task = new ServiceTask();
    task.setTaskNo(generateTaskNo());  // T-yyMM-NNN
    task.setTaskType(plan.getPlanType());  // INSPECTION 或 PM
    task.setSource("PLAN");
    task.setSourceRef(String.valueOf(planId));  // 来源引用
    task.setContractId(plan.getContractId());
    task.setCustomerId(contract.getCustomerId());
    task.setInstrumentId(plan.getInstrumentId());
    // faultDesc 取自 contract_instrument 的 inspectionReq 或 pmReq
    task.setFaultDesc("INSPECTION".equals(plan.getPlanType())
        ? ci.getInspectionReq() : ci.getPmReq());
    task.setPriority("NORMAL");
    task.setIsFree(1);  // AMC 下免费
    task.setStatus("NEW");
    if (plan.getScheduledEngineerId() != null) {
        task.setPrimaryEngineerId(plan.getScheduledEngineerId());
        task.setStatus("DISPATCHED");  // 已预派则直接进 DISPATCHED
    }
    task.setCreatedBy(AuthContext.current().userId());
    taskMapper.insert(task);

    // 5. 更新 plan
    plan.setTaskId(task.getId());
    plan.setStatus("SCHEDULED");
    plan.setActualDate(LocalDate.now());
    plan.setUpdatedAt(LocalDateTime.now());
    servicePlanMapper.updateById(plan);

    return task.getId();
}
```

### 1.5 Controller 改动

**文件**：`backend/src/main/java/com/rms/plan/controller/ServicePlanController.java`

新增端点：

| Method | Path | Role | 请求体 | 响应 |
|---|---|---|---|---|
| GET | `/service-plans` | all | `?from=&to=&status=&engineerId=&contractId=&page=&size=` | `PageResult<PlanVO>` |
| GET | `/service-plans/my-upcoming` | all | `?days=30` | `List<PlanVO>` |
| POST | `/service-plans/{id}/assign` | BOSS/STAFF | `{ engineerId }` | void |
| POST | `/service-plans/{id}/generate-task` | BOSS/STAFF | -- | `{ taskId }` |
| POST | `/service-plans/batch-generate-tasks` | BOSS/STAFF | `{ ids: [1,2,3] }` | `{ taskIds }` |
| POST | `/service-plans/{id}/skip` | BOSS/STAFF | `{ reason }` | void |
| PUT | `/service-plans/{id}/reschedule` | BOSS/STAFF | `{ plannedDate }` | void |

### 1.6 ContractService 改动

**文件**：`backend/src/main/java/com/rms/contract/service/ContractService.java`

改动 `insertSpreadPlans()` — 生成 plan 时计算窗口：
```java
plan.setExecutionWindowStart(plannedDate.minusDays(15));
plan.setExecutionWindowEnd(plannedDate.plusDays(15));
```

改动 `terminate()` — 终止合同时取消未完成计划：
```java
// 在 terminate() 方法末尾追加
servicePlanMapper.update(null, new LambdaUpdateWrapper<ServicePlan>()
    .eq(ServicePlan::getContractId, contract.getId())
    .in(ServicePlan::getStatus, "PENDING", "SCHEDULED")
    .set(ServicePlan::getStatus, "CANCELLED")
    .set(ServicePlan::getSkipReason, "合同终止: " + reason));
```

### 1.7 前端：Calendar.vue 重写

**文件**：`admin-web/src/views/Calendar.vue`

功能规格：
- **视图切换**：月视图（默认）/ 周视图
- **日历格子**：每格显示当日计划数量 badge，点击展开当日计划列表
- **计划卡片**：显示客户名、仪器、类型（巡检蓝/PM 绿）、工程师、状态
- **点击计划** → 弹出 `el-popover` 操作面板：
  - 分配工程师（el-select 选工程师）
  - 生成任务（确认后调 API）
  - 跳过（需填原因）
  - 改期（日期选择器，校验在窗口内）
- **批量操作**：勾选多条 → 批量生成任务
- **过滤栏**：工程师下拉、合同搜索、状态多选
- **KPI 卡片**：本月待执行 / 已排 / 已完成 / 已跳过 / 逾期（PENDING 且 planned_date < 今天）
- **数据源**：`GET /service-plans?from=&to=&status=&engineerId=&page=&size=`

### 1.8 手机端：TabBar + 我的计划

#### 1.8.1 TabBar 导航

**改动文件**：`mobile/src/pages.json`

新增 tabBar 配置：
```json
{
  "tabBar": {
    "color": "#999",
    "selectedColor": "#1890ff",
    "backgroundColor": "#fff",
    "borderStyle": "white",
    "list": [
      { "pagePath": "pages/index/index", "text": "任务", "iconPath": "static/tab/home.png", "selectedIconPath": "static/tab/home-active.png" },
      { "pagePath": "pages/plan/index", "text": "计划", "iconPath": "static/tab/calendar.png", "selectedIconPath": "static/tab/calendar-active.png" },
      { "pagePath": "pages/profile/index", "text": "我的", "iconPath": "static/tab/user.png", "selectedIconPath": "static/tab/user-active.png" }
    ]
  }
}
```

需准备 6 个 tabBar 图标文件（`mobile/src/static/tab/`）。

#### 1.8.2 我的计划页

**新建文件**：`mobile/src/pages/plan/index.vue`

功能规格：
- **KPI 卡片行**：待执行数、本周计划数、逾期数
- **时间线展示**：未来 30 天计划，按周分组
- **每条显示**：日期、客户名、仪器、类型（巡检蓝/PM 绿）、服务要求（inspectionReq/pmReq）、状态标签
- **状态标签**：待执行（橙）、已排（蓝）、已完成（绿）、已跳过（灰）
- **点击** → 弹出操作面板：
  - PENDING 状态：「生成任务」「跳过」「改期」
  - SCHEDULED 状态：跳转任务详情
  - DONE 状态：只读完成信息
- **逾期标红**：planned_date < 今天且 status == PENDING
- **下拉刷新**：重新加载数据
- **数据源**：`GET /service-plans/my-upcoming?days=30`

**改动文件**：`mobile/src/pages/index/index.vue` — 首页移除"我的计划"入口（已由 tabBar 替代）

#### 1.8.3 后端端点

`GET /service-plans/my-upcoming` 返回数据增加 `taskNo`（已关联任务时）和 `contractNo`，方便手机端展示。

---

## 阶段二：成本透明化

### 2.1 现状分析

**已有**：
- `task_cost_summary` 表（per-task 成本汇总）
- `CostController.recompute()` — 单任务成本重算（工时+配件+费用）
- `AmcCustomerController` — 有成本聚合逻辑，但只对 AMC 合同有效，且全部 inline 在 controller 里
- `ContractDetail.vue` — 有基本信息/仪器/任务 Tab，但没有成本 Tab
- `InstrumentDetail.vue` — 只读，无成本信息

**缺失**：
- 没有通用的合同级成本聚合服务
- REPAIR/RELOCATION 合同没有成本视图
- 仪器详情没有成本历史
- 成本数据是实时计算，无缓存

### 2.2 新建 ContractLedgerService

**文件**：`backend/src/main/java/com/rms/cost/service/ContractLedgerService.java`

从 `AmcCustomerController` 抽取成本聚合逻辑，做成通用服务。

方法清单：

| 方法 | 返回 | 说明 |
|---|---|---|
| `getLedger(contractId)` | `ContractLedgerVO` | 总览 |
| `getByInstrument(contractId)` | `List<InstrumentCostRow>` | 按仪器分组 |
| `getByEngineer(contractId)` | `List<EngineerCostRow>` | 按工程师分组 |
| `getMonthlyTrend(contractId)` | `List<MonthlyCostRow>` | 最近 12 个月 |

**ContractLedgerVO 结构**：
```java
public class ContractLedgerVO {
    private Long contractId;
    private BigDecimal contractAmount;      // 合同金额
    private BigDecimal totalCost;           // 已发生成本
    private BigDecimal laborCost;           // 人工
    private BigDecimal partsCostBear;       // 配件（我方承担）
    private BigDecimal partsCostBillable;   // 配件（客户自付）
    private BigDecimal expenseCost;         // 费用
    private BigDecimal revenue;             // 收入
    private BigDecimal grossProfit;         // 毛利
    private BigDecimal costRatio;           // 成本率 %
    private Integer taskCount;              // 任务总数
    private Integer completedTaskCount;     // 已完成任务数
}
```

**聚合 SQL**（在 ContractLedgerMapper 中写）：
```sql
-- 总览
SELECT
  c.id AS contract_id,
  c.amount AS contract_amount,
  COALESCE(SUM(tcs.total_cost), 0) AS total_cost,
  COALESCE(SUM(tcs.labor_cost), 0) AS labor_cost,
  COALESCE(SUM(tcs.parts_cost_bear), 0) AS parts_cost_bear,
  COALESCE(SUM(tcs.parts_cost_billable), 0) AS parts_cost_billable,
  COALESCE(SUM(tcs.expense_cost), 0) AS expense_cost,
  COALESCE(SUM(tcs.revenue), 0) AS revenue,
  COALESCE(SUM(tcs.gross_profit), 0) AS gross_profit,
  COUNT(st.id) AS task_count,
  SUM(CASE WHEN st.status IN ('DONE','VERIFIED','CLOSED') THEN 1 ELSE 0 END) AS completed_task_count
FROM contract c
LEFT JOIN service_task st ON st.contract_id = c.id
LEFT JOIN task_cost_summary tcs ON tcs.task_id = st.id
WHERE c.id = #{contractId}
GROUP BY c.id, c.amount;

-- 按仪器分组
SELECT
  st.instrument_id,
  i.brand, i.model, i.serial_no,
  COALESCE(SUM(tcs.total_cost), 0) AS total_cost,
  COALESCE(SUM(tcs.labor_cost), 0) AS labor_cost,
  COALESCE(SUM(tcs.parts_cost_bear + tcs.parts_cost_billable), 0) AS parts_cost,
  COUNT(st.id) AS task_count
FROM service_task st
LEFT JOIN task_cost_summary tcs ON tcs.task_id = st.id
LEFT JOIN instrument i ON i.id = st.instrument_id
WHERE st.contract_id = #{contractId}
GROUP BY st.instrument_id, i.brand, i.model, i.serial_no
ORDER BY total_cost DESC;

-- 按月分组（最近 12 个月）
SELECT
  DATE_FORMAT(st.created_at, '%Y-%m') AS month,
  COALESCE(SUM(tcs.total_cost), 0) AS total_cost,
  COALESCE(SUM(tcs.labor_cost), 0) AS labor_cost,
  COALESCE(SUM(tcs.parts_cost_bear + tcs.parts_cost_billable), 0) AS parts_cost,
  COALESCE(SUM(tcs.expense_cost), 0) AS expense_cost
FROM service_task st
LEFT JOIN task_cost_summary tcs ON tcs.task_id = st.id
WHERE st.contract_id = #{contractId}
  AND st.created_at >= DATEADD('MONTH', -12, CURRENT_DATE)
GROUP BY DATE_FORMAT(st.created_at, '%Y-%m')
ORDER BY month;
```

### 2.3 Controller 端点

**文件**：`backend/src/main/java/com/rms/contract/controller/ContractController.java`

新增端点：

| Method | Path | Role | 响应 |
|---|---|---|---|
| GET | `/contracts/{id}/ledger` | BOSS/STAFF | `ContractLedgerVO`（含 byInstrument + byEngineer + monthlyTrend） |

### 2.4 前端：ContractDetail.vue 新增"成本台账" Tab

**文件**：`admin-web/src/views/ContractDetail.vue`

新增第 N 个 Tab（在现有"基本信息/仪器清单/关联任务"之后）：

**布局**：
```
┌─ KPI 卡片行 ──────────────────────────────────────────────┐
│ 已发生成本  │ 合同金额  │ 预估毛利  │ 成本率  │ 任务数  │
└──────────────────────────────────────────────────────────┘
┌─ 按仪器成本排行 ──────────────────────────────────────────┐
│ 仪器名 | 品牌型号 | 序列号 | 任务数 | 人工 | 配件 | 费用 | 合计 │
│ ...                                                      │
└──────────────────────────────────────────────────────────┘
┌─ 月度趋势图（ECharts bar chart）─────────────────────────┐
│ X轴: 月份, Y轴: 金额, 系列: 人工/配件/费用               │
└──────────────────────────────────────────────────────────┘
┌─ 按工程师工时 ───────────────────────────────────────────┐
│ 工程师 | 任务数 | 总工时 | 工时成本 | 是否外协           │
│ ...                                                      │
└──────────────────────────────────────────────────────────┘
```

**数据源**：`GET /contracts/{id}/ledger`

### 2.5 前端：InstrumentDetail.vue 成本补全

**文件**：`admin-web/src/views/InstrumentDetail.vue`

改动：
1. KPI 卡片行：历史总成本、任务总数、平均单次成本
2. 维修历史表格：改用后端 `instrumentId` 过滤（当前是加载全部任务后客户端过滤，非常低效）
3. 状态列：用 `status.js` 的标签映射（当前显示原始枚举值）
4. 覆盖状态：显示当前 AMC/质保/无覆盖

**后端改动**：
- `InstrumentController` — `GET /instruments/{id}` 返回值增加 `coverageStatus`（复用 `CoverageService.check()`）
- `ServiceTaskController` — `GET /tasks` 支持 `instrumentId` 参数过滤

### 2.6 手机端：任务成本查看增强

**改动文件**：`mobile/src/pages/task/detail.vue`

当前已有成本摘要（labor/parts/expenses/total），需增强：
- 成本明细可展开（点击查看明细列表）
- 配件明细：品名、数量、单价、承担方（合同/客户）
- 工时明细：工程师、开始-结束时长、工时费
- 费用明细：类型、金额、审批状态

**数据源**：复用 `GET /cost/task/{id}`（已有），后端需返回明细数组

---

## 阶段三：管理者工作台

### 3.1 Dashboard 改造

**文件**：`admin-web/src/views/Dashboard.vue`（重写）

当前问题：标题是"工作台"但实际是客户列表。

改造为真正的管理者 Dashboard：

**布局**：
```
┌─ KPI 卡片行 ──────────────────────────────────────────────┐
│ 客户总数  │ 活跃合同  │ 本月任务  │ 本月成本  │ 待办数  │
└──────────────────────────────────────────────────────────┘
┌─ 待办事项 ────────────────┐┌─ 本周维保计划 ──────────────┐
│ • 未派工任务 (3)          ││ 周一: 客户A-仪器1 巡检      │
│ • 待审批采购 (2)          ││ 周三: 客户B-仪器2 PM        │
│ • 待审批费用 (5)          ││ 周五: 客户A-仪器3 巡检      │
│ • 即将到期合同 (1)        ││ ...                         │
└───────────────────────────┘└──────────────────────────────┘
┌─ 成本概览 ────────────────────────────────────────────────┐
│ 合同成本率排行（前 5）                                      │
│ 客户A-HT2604-001 ████████░░ 78% ¥156,000/¥200,000        │
│ 客户B-HT2603-005 ██████░░░░ 62% ¥93,000/¥150,000         │
│ ...                                                        │
└──────────────────────────────────────────────────────────┘
┌─ 快捷入口 ────────────────────────────────────────────────┐
│ [新建客户] [新建合同] [新建报修] [查看日历] [仓库管理]     │
└──────────────────────────────────────────────────────────┘
```

**数据源**：
- KPI：复用 `GET /stats/dashboard`
- 待办：`GET /tasks?status=NEW&size=5` + `GET /purchase-requests?status=PENDING_REVIEW,PENDING_APPROVAL&size=5` + `GET /cost/expense/pending`
- 本周计划：`GET /service-plans?from=本周一&to=本周日&status=PENDING,SCHEDULED`
- 成本排行：`GET /contracts?status=ACTIVE` 前 5 条的 costRatio

### 3.2 客户管理路由修正

**改动文件**：`admin-web/src/router/index.js`

当前问题：
- `Customers.vue` 是死文件（没有路由）
- `Dashboard.vue` 兼做客户列表
- 合同管理入口藏在 DataBoard 里

改动：
```js
// 侧边栏"工作台" → 重写的 Dashboard
{ path: '/dashboard', component: () => import('../views/Dashboard.vue') },

// 侧边栏"客户管理" → 独立客户列表（当前 Customers.vue 接入路由）
{ path: '/customers', component: () => import('../views/Customers.vue') },

// 侧边栏"合同管理" → 合同列表（当前 Contracts.vue 接入路由）
{ path: '/contracts', component: () => import('../views/Contracts.vue') },
```

**改动文件**：`admin-web/src/App.vue`（侧边栏菜单）

新增菜单项：
- "客户管理" — 图标 `User`，路由 `/customers`，BOSS/STAFF 可见
- "合同管理" — 图标 `Document`，路由 `/contracts`，BOSS/STAFF 可见

### 3.3 客户详情补全

**文件**：`admin-web/src/views/CustomerDetail.vue`

改动：
1. 客户基本信息区增加"编辑"按钮 → 弹出 el-dialog 编辑表单
2. 调用 `PUT /customers/{id}`（后端已存在，前端没接入）
3. 新增"联系人" Tab（如果后端 `customer_contact` 表有数据则显示，否则显示"暂无联系人"）

### 3.4 手机端：客户详情页

**新建文件**：`mobile/src/pages/customer/detail.vue`

功能规格：
- **基本信息卡片**：客户名、级别（VIP/A/B/C）、区域、行业、地址
- **合同列表**：该客户下所有合同，显示合同编号、类型、状态、金额
- **仪器列表**：该客户下所有仪器，显示品牌型号、序列号、覆盖状态
- **最近任务**：最近 10 条任务，显示任务号、状态、类型、日期
- **数据源**：`GET /customers/{id}`（后端需返回关联的合同/仪器/任务摘要）

**改动文件**：`mobile/src/pages/customer/list.vue` — 点击跳转详情页（替换当前 toast）

### 3.5 手机端：知识库详情页

**新建文件**：`mobile/src/pages/knowledge/detail.vue`

功能规格：
- 文档标题、类型标签、品牌型号
- Markdown/富文本内容渲染（使用 `rich-text` 组件）
- 收藏按钮
- **数据源**：`GET /knowledge/docs/{id}`

**改动文件**：`mobile/src/pages/knowledge/list.vue` — 点击跳转详情页（替换当前 alert）

---

## 阶段四：任务域补全

### 4.1 状态机扩展

#### 数据库改动（V20，与阶段一合并在同一个迁移文件）

```sql
-- service_task 增加字段
ALTER TABLE service_task ADD COLUMN IF NOT EXISTS cancelled_at DATETIME;
ALTER TABLE service_task ADD COLUMN IF NOT EXISTS cancelled_reason VARCHAR(500);
ALTER TABLE service_task ADD COLUMN IF NOT EXISTS quotation_status VARCHAR(20);
```

注意：`source_ref` 已在 V19 添加。`quotation_id` 和 `quotation_approved_at` 已在 V19 添加。

#### Entity 改动

**文件**：`backend/src/main/java/com/rms/task/entity/ServiceTask.java`

新增字段：
```java
private LocalDateTime cancelledAt;
private String cancelledReason;
private String quotationStatus;  // DRAFT/SENT/APPROVED/REJECTED
```

#### Service 改动

**文件**：`backend/src/main/java/com/rms/task/service/ServiceTaskService.java`

`transition()` 方法扩展转换路径：

```java
// 当前已有：DISPATCHED→ONSITE, ONSITE→DIAGNOSED, DIAGNOSED→REPAIRING,
//          REPAIRING→DONE, DONE→VERIFIED, VERIFIED→CLOSED

// 新增：
ALLOWED_TRANSITIONS.put("DISPATCHED", Set.of("EN_ROUTE", "ONSITE", "CANCELLED"));
ALLOWED_TRANSITIONS.put("EN_ROUTE", Set.of("ONSITE"));
ALLOWED_TRANSITIONS.put("DIAGNOSED", Set.of("REPAIRING", "QUOTING", "CANCELLED"));
ALLOWED_TRANSITIONS.put("QUOTING", Set.of("REPAIRING", "CLOSED"));
ALLOWED_TRANSITIONS.put("REPAIRING", Set.of("DONE", "ONSITE", "CANCELLED"));

// 新增 cancel() 方法
public void cancel(Long taskId, String reason) {
    ServiceTask task = mapper.selectById(taskId);
    if (Set.of("CLOSED", "CANCELLED").contains(task.getStatus())) {
        throw BizException.of(400, "该状态不可取消");
    }
    task.setStatus("CANCELLED");
    task.setCancelledAt(LocalDateTime.now());
    task.setCancelledReason(reason);
    mapper.updateById(task);
}
```

角色限制：
```java
// 在 transition() 中增加角色检查
if (AuthContext.isEngineerOnly()) {
    Set<String> engineerAllowed = Set.of("EN_ROUTE", "ONSITE", "DIAGNOSED", "REPAIRING", "DONE");
    if (!engineerAllowed.contains(toStatus)) {
        throw BizException.of(403, "工程师无权执行此状态变更");
    }
}
```

#### Controller 改动

**文件**：`backend/src/main/java/com/rms/task/controller/ServiceTaskController.java`

新增端点：
```java
@PostMapping("/{id}/cancel")
@RequireRole({Roles.BOSS, Roles.STAFF})
public R<Void> cancel(@PathVariable Long id, @RequestBody Map<String, String> body) {
    service.cancel(id, body.get("reason"));
    return R.ok();
}
```

#### 前端改动

**`admin-web/src/constants/status.js`**：
```js
export const TASK_STATUS = {
  // 已有：NEW, DISPATCHED, ONSITE, DIAGNOSED, REPAIRING, DONE, VERIFIED, CLOSED, CANCELLED
  // 新增：
  EN_ROUTE: { label: '在途中', tag: 'warning' },
  QUOTING: { label: '报价中', tag: 'warning' },
}
```

**`admin-web/src/views/Tasks.vue`** — 看板新增 EN_ROUTE 和 QUOTING 列

**`admin-web/src/views/TaskDetail.vue`**：
- 状态流转按钮适配新状态
- 新增"取消任务"按钮（BOSS/STAFF 可见，弹出确认框填原因）

**`mobile/src/pages/task/detail.vue`**：
- 状态按钮适配 EN_ROUTE/ONSITE/DIAGNOSED/QUOTING/DONE
- 新增"取消"按钮

### 4.2 工作日志

#### Entity

**新建文件**：`backend/src/main/java/com/rms/task/entity/TaskWorklog.java`

映射 `task_worklog` 表（V19 已建）：
```java
@Data
@TableName("task_worklog")
public class TaskWorklog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private String logType;    // PHOTO/VIDEO/TEXT/CHECKIN
    private String content;
    private String fileUrl;
    private Long fileSize;
    private Integer duration;  // 视频/语音秒数
    private BigDecimal lng;
    private BigDecimal lat;
    private Long createdBy;
    private LocalDateTime createdAt;
}
```

#### Mapper

**新建文件**：`backend/src/main/java/com/rms/task/mapper/TaskWorklogMapper.java`
```java
@Mapper
public interface TaskWorklogMapper extends BaseMapper<TaskWorklog> {
}
```

#### Service

**新建文件**：`backend/src/main/java/com/rms/task/service/WorklogService.java`

方法：
- `list(taskId)` → `List<TaskWorklog>`
- `create(taskId, logType, content, fileUrl, lng, lat)` → `Long`
- `uploadFile(file)` → `String url`（复用 `TaskAttachmentService` 的存储逻辑）

#### Controller

**新建文件**：`backend/src/main/java/com/rms/task/controller/WorklogController.java`

| Method | Path | Role | 说明 |
|---|---|---|---|
| GET | `/tasks/{taskId}/worklogs` | all | 工作日志列表 |
| POST | `/tasks/{taskId}/worklogs` | all | 创建日志（文本/照片 URL） |
| POST | `/tasks/{taskId}/worklogs/upload` | all | 上传文件后创建日志 |

#### 前端改动

**`admin-web/src/views/TaskDetail.vue`** — 新增"工作日志" Tab：
- el-timeline 时间线展示
- 每条显示：时间、类型标签、内容文字、照片缩略图
- 底部"添加日志"按钮 → el-dialog（类型选择、文字输入、el-upload 照片）

**`mobile/src/pages/task/detail.vue`** — 新增日志区域：
- 拍照（`uni.chooseImage`）+ 文字 + GPS → 提交
- 历史日志列表

### 4.3 报价流程

#### Entity

**新建文件**：`backend/src/main/java/com/rms/task/entity/TaskQuotation.java`

映射 `task_quotation` 表（V19 已建）：
```java
@Data
@TableName("task_quotation")
public class TaskQuotation {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private String quoteNo;           // Q-yyMM-NNN
    private String itemsJson;         // [{name, qty, unit, unitPrice, amount, note}]
    private BigDecimal laborAmount;
    private BigDecimal partsAmount;
    private BigDecimal expenseAmount;
    private BigDecimal taxRate;
    private BigDecimal totalAmount;
    private Integer validDays;        // 默认 7
    private String status;            // DRAFT/SENT/CUSTOMER_APPROVED/REJECTED
    private Long internalApprovedBy;
    private LocalDateTime internalApprovedAt;
    private String customerConfirmedBy;
    private LocalDateTime customerConfirmedAt;
    private String fileUrl;
    private String remark;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
```

#### Service + Controller

**新建文件**：`backend/src/main/java/com/rms/task/service/QuotationService.java`

方法：
- `create(taskId, items, amounts)` → `Long quotationId`（自动生成 quoteNo，状态 DRAFT）
- `sendToCustomer(quotationId)`（DRAFT → SENT）
- `customerApprove(quotationId, confirmedBy)`（SENT → CUSTOMER_APPROVED）
- `reject(quotationId, reason)`（SENT → REJECTED）
- `getByTaskId(taskId)` → `TaskQuotation`

**新建文件**：`backend/src/main/java/com/rms/task/controller/QuotationController.java`

| Method | Path | Role |
|---|---|---|
| GET | `/tasks/{taskId}/quotation` | all |
| POST | `/tasks/{taskId}/quotation` | BOSS/STAFF |
| POST | `/quotations/{id}/send` | BOSS/STAFF |
| POST | `/quotations/{id}/customer-approve` | all（客户小程序） |
| POST | `/quotations/{id}/reject` | all |

#### 前端改动

**`admin-web/src/views/TaskDetail.vue`** — DIAGNOSED 状态时显示"报价" Tab：
- 报价明细编辑（el-table 可编辑行：品名、数量、单价、金额）
- 金额自动计算（人工+配件+费用+税）
- 状态流转按钮：发送客户 / 客户确认

**`mobile/src/pages/task/detail.vue`** — QUOTING 状态时显示报价查看/确认

### 4.4 验收签字

#### Entity

**新建文件**：`backend/src/main/java/com/rms/task/entity/TaskAcceptance.java`

映射 `task_acceptance` 表（V19 已建），字段同模块文档 06 §2.9。

#### Service + Controller

**新建文件**：`backend/src/main/java/com/rms/task/service/AcceptanceService.java`

方法：
- `create(taskId, signerName, signerPhone, signatureUrl, rating, comment)` → `Long`
- `getByTaskId(taskId)` → `TaskAcceptance`

**新建文件**：`backend/src/main/java/com/rms/task/controller/AcceptanceController.java`

| Method | Path | Role |
|---|---|---|
| GET | `/tasks/{taskId}/acceptance` | all |
| POST | `/tasks/{taskId}/acceptance` | all |

验收成功后触发 `ServiceTaskService.transition(taskId, "VERIFIED")`。

#### 前端改动

**`mobile/src/pages/task/detail.vue`** — DONE 状态时显示"验收签字"：
- canvas 签名板（已有实现，对接新 API）
- 评分（el-rate 1-5 星）
- 评价（textarea）
- 签字人姓名+电话

### 4.5 诊断记录持久化

#### Entity

**新建文件**：`backend/src/main/java/com/rms/task/entity/TaskDiagnosis.java`

映射 `task_diagnosis` 表（V19 已建），字段同模块文档 06 §2.3。

#### 改动

**`backend/src/main/java/com/rms/ai/controller/AiController.java`** — `intake/create-task` 流程中，诊断完成后写入 `task_diagnosis`。

**`admin-web/src/views/TaskDetail.vue`** — AI 诊断结果从瞬时显示改为持久化回查。

### 4.6 手机端：现场作业全流程

本节是手机端最核心的改动，覆盖工程师从出发到验收的完整现场作业流程。

#### 4.6.1 签到打卡系统

**改动文件**：`mobile/src/pages/task/detail.vue`

当前实现：只有简单的"开始计时/停止计时"按钮（调 `POST /cost/task/{id}/timesheet`）。

改造为完整的签到打卡流：

**打卡按钮区域**（根据任务状态动态显示）：

| 任务状态 | 可用打卡按钮 | 调用 API |
|---|---|---|
| DISPATCHED | 「出发」| `POST /tasks/{id}/checkin` eventType=DEPART |
| EN_ROUTE | 「到达」| `POST /tasks/{id}/checkin` eventType=ARRIVE |
| ONSITE | 「开工」「暂停」| eventType=START_WORK / PAUSE |
| DIAGNOSED/REPAIRING | 「暂停」「完成」| eventType=PAUSE / LEAVE |
| PAUSE 状态中 | 「继续」| eventType=RESUME |

**打卡交互流程**：
1. 点击打卡按钮 → 自动获取 GPS（`uni.getLocation`，type'gcj02'）
2. 显示确认弹窗：当前位置地址、GPS 精度、可选拍照佐证
3. 确认 → 调用 `POST /tasks/{id}/checkin`，body 含 `{ eventType, lng, lat, accuracyMeters, photoUrl? }`
4. 成功 → 更新页面状态，显示打卡时间线

**打卡时间线**：
- 显示在任务详情页顶部，展示今日所有打卡事件
- 每条：时间、类型（出发/到达/开工/暂停/继续/离开）、GPS 地址
- 当前进行中的状态高亮

**GPS 异常处理**：
- GPS 获取失败 → 允许手动打卡但需填写原因（source=MANUAL, note 必填）
- ARRIVE 距离站点 > 500m → 提示"距离较远，是否确认到达？"
- 离线状态 → 缓存到本地，恢复网络后自动同步

**后端改动**：
- `ServiceTaskController` — 新增 `POST /tasks/{id}/checkin` 端点
- `ServiceTaskService.checkin(taskId, eventType, lng, lat, accuracyMeters, photoUrl)` — 写入 task_timesheet + 自动推进任务状态（DEPART→EN_ROUTE, ARRIVE→ONSITE）

#### 4.6.2 诊断记录填写

**新建文件**：`mobile/src/pages/task/diagnosis.vue`（或在 task/detail.vue 中内嵌区域）

功能规格：
- **症状描述**：textarea，必填，最少 10 字
- **AI 辅助按钮**：点击调用 `POST /ai/diagnose`（传入仪器品牌型号+症状），返回 TOP-3 原因建议
- **最终原因**：下拉选择或手动输入
- **解决方案**：textarea，必填
- **复发风险**：textarea，可选
- **提交** → `POST /tasks/{id}/diagnosis`，任务状态 ONSITE→DIAGNOSED

**数据源**：
- 仪器信息从当前任务详情获取
- AI 诊断复用已有 `POST /ai/diagnose`

#### 4.6.3 工作日志

**改动文件**：`mobile/src/pages/task/detail.vue` — 新增"工作日志"区域

功能规格：
- **日志时间线**：el-timeline 展示，每条显示时间、类型标签、内容、照片缩略图
- **添加日志**：底部浮动按钮，点击弹出操作面板：
  - 「拍照」→ `uni.chooseImage` + GPS → 上传 → `POST /tasks/{id}/worklogs` logType=PHOTO
  - 「文字」→ textarea 输入 → `POST /tasks/{id}/worklogs` logType=TEXT
  - 「语音」→ `uni.getRecorderManager()` 录音 → 上传音频 → 后端转写 → logType=VOICE
  - 「签到」→ GPS + 备注 → logType=CHECKIN
- 每条日志自动附带 GPS 坐标
- 照片支持预览（`uni.previewImage`）

**数据源**：
- 列表：`GET /tasks/{id}/worklogs`
- 创建：`POST /tasks/{id}/worklogs`

#### 4.6.4 报价查看与确认

**改动文件**：`mobile/src/pages/task/detail.vue` — QUOTING 状态时显示报价区域

功能规格：
- 报价明细表格（品名、数量、单价、金额）
- 合计金额
- 「确认报价」按钮 → `POST /quotations/{id}/customer-approve`
- 「拒绝」按钮 → 填写原因 → `POST /quotations/{id}/reject`

#### 4.6.5 验收签字

**改动文件**：`mobile/src/pages/task/detail.vue` — DONE 状态时显示验收区域

功能规格：
- **签名板**：canvas 画板（已有实现，对接新 API）
- **签字人信息**：姓名、电话
- **评分**：5 星评分
- **评价**：textarea
- **提交** → `POST /tasks/{id}/acceptance`，任务状态 DONE→VERIFIED

#### 4.6.6 配件/耗材登记增强

**改动文件**：`mobile/src/pages/task/detail.vue`

当前已有配件登记（从库存选择、填数量、选承担方），需增强：
- 耗材登记（与配件类似，独立 Tab 或区域）
- 条码扫描添加配件（`uni.scanCode` 扫描配件条码）
- 已登记列表可删除

---

## 阶段五：服务计划高级功能

### 5.1 合同终止联动

已包含在阶段一 1.6 节。

### 5.2 计划重新生成

**文件**：`backend/src/main/java/com/rms/contract/service/ContractService.java`

新增方法：
```java
public void regeneratePlans(Long contractId) {
    // 1. 删除该合同所有 PENDING/SCHEDULED 计划
    servicePlanMapper.delete(new LambdaQueryWrapper<ServicePlan>()
        .eq(ServicePlan::getContractId, contractId)
        .in(ServicePlan::getStatus, "PENDING", "SCHEDULED"));

    // 2. 重新生成
    Contract contract = contractMapper.selectById(contractId);
    generatePlansForContract(contract);
}
```

**Controller 端点**：
```java
@PostMapping("/{id}/regenerate-plans")
@RequireRole({Roles.BOSS, Roles.STAFF})
public R<Void> regeneratePlans(@PathVariable Long id) {
    service.regeneratePlans(id);
    return R.ok();
}
```

### 5.3 节假日避让

**数据库改动**（V20 或 V21）：
```sql
CREATE TABLE IF NOT EXISTS holiday (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    holiday_date DATE NOT NULL,
    name VARCHAR(50) NOT NULL,
    year INT NOT NULL,
    is_active TINYINT DEFAULT 1
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_holiday_date ON holiday(holiday_date);
```

**改动**：`ContractService.insertSpreadPlans()` — 生成计划时检查 planned_date 是否在 holiday 表中，如果是则前后移 1 天。

### 5.4 手机端：工程师位置上报

**改动文件**：`mobile/src/pages/index/index.vue`（或 `mobile/src/utils/location.js` 工具模块）

功能规格：
- **前台上报**：App 在前台且有进行中任务时，每 5 分钟上报一次 GPS
- **后台上报**：App 切到后台时，每 30 分钟上报一次（使用 `uni.onBackgroundGeOChange` 或原生插件）
- **上报接口**：`POST /engineers/me/location` body `{ lng, lat, accuracyMeters }`
- **触发条件**：工程师有状态为 EN_ROUTE/ONSITE/DIAGNOSED/REPAIRING 的任务时才上报
- **省电策略**：无进行中任务时停止上报；GPS 精度 > 100m 时跳过本次上报

**后端改动**：
- `EngineerController` — 新增 `POST /engineers/me/location` 端点
- `Engineer` entity — 新增 `currentLng`, `currentLat`, `lastLocationTime` 字段（V20 迁移）
- 更新 `engineer` 表的 `current_lng/current_lat/last_location_time`

---

## 阶段六：库存 + 财务补全

### 6.1 配件 SKU 管理

**文件**：`backend/src/main/java/com/rms/inventory/controller/InventoryController.java`

新增端点：

| Method | Path | Role | 说明 |
|---|---|---|---|
| POST | `/inventory/parts` | BOSS/STAFF | 创建配件 SKU |
| PUT | `/inventory/parts/{id}` | BOSS/STAFF | 编辑配件 |
| DELETE | `/inventory/parts/{id}` | BOSS/STAFF | 删除配件（如有流水则禁止） |

**文件**：`admin-web/src/views/Warehouse.vue`

配件 Tab 增加"新增配件"按钮 + 编辑/删除操作列。

### 6.2 财务补全

**文件**：`backend/src/main/java/com/rms/finance/controller/FinanceController.java`

已有 `POST /finance/invoices` 和 `POST /finance/payments`（后端已实现），前端没有接入。

**文件**：`admin-web/src/views/Finance.vue`

改动：
1. 发票 Tab 增加"新建发票" el-dialog（客户选择、金额、税率、类型）
2. 回款 Tab 增加"录入回款" el-dialog（客户、金额、日期、方式、凭证号）
3. 发票行增加"作废"按钮
4. 发票编号改为后端自动生成（当前是前端 `Date.now()`）

### 6.3 手机端：我的报销

**新建文件**：`mobile/src/pages/expense/list.vue`

功能规格：
- **KPI 卡片**：本月报销总额、待审批金额、已审批金额
- **报销列表**：按时间倒序，显示类型、金额、状态（待审批橙/已通过绿/已拒绝红）、关联任务号
- **筛选**：状态 Tab（全部/待审批/已通过/已拒绝）
- **下拉刷新 + 加载更多**
- **数据源**：`GET /cost/expense?engineerId=me&page=&size=`

**新建文件**：`mobile/src/pages/expense/detail.vue`

功能规格：
- 报销详情：类型、金额、发票图片、关联任务、审批状态、审批人、审批时间
- 待审批状态可撤回

**改动文件**：`mobile/src/pages/task/detail.vue` — 报销登记后跳转报销详情

**改动文件**：`mobile/src/pages.json` — 注册 expense/list 和 expense/detail 页面

---

## 阶段七：AI + 知识库

### 7.1 Report Agent

**新建文件**：`ai-service/app/agents/report.py`

系统角色：维修报告撰写专家。输入：任务上下文（故障/诊断/成本/配件/照片）。输出：结构化 Markdown 报告（5 个章节：概述、故障分析、处理过程、测试结果、建议）。

**改动文件**：`ai-service/app/main.py` — 新增 `POST /agent/report/task`

**改动文件**：`backend/.../ai/AiGatewayClient.java` — 新增 `reportTask()` 方法

### 7.2 知识库完善

**文件**：`backend/src/main/java/com/rms/knowledge/controller/KnowledgeController.java`

新增端点：
- `PUT /knowledge/docs/{id}` — 编辑
- `DELETE /knowledge/docs/{id}` — 删除

**文件**：`admin-web/src/views/Knowledge.vue`

"新建文档"按钮接入 el-dialog（标题、类型、品牌型号、内容 textarea）。

### 7.3 NL2SQL（低优先级）

**新建文件**：`ai-service/app/agents/nl2sql.py`

自然语言 → SQL 查询 → 返回结果表格。老板用自然语言查报表。

---

## 阶段八：数据隔离 + 体验优化

### 8.1 数据隔离

| Controller | 改动 |
|---|---|
| `ServicePlanController` | ENGINEER 只能看 `scheduled_engineer_id = me` 的计划 |
| `InventoryController` | ENGINEER 不可见 `avg_cost` / `unit_price` 字段 |
| `ProcurementController` | ENGINEER 只看自己申请的采购 |
| `EngineerController` | ENGINEER 不可见外包公司详情和费率 |

### 8.2 分页补全

当前大部分列表只加载前 50 条，需要补全服务端分页：

| 视图 | 当前 | 改动 |
|---|---|---|
| Dashboard.vue | 无分页 | 用 KPI 不需要分页 |
| Customers.vue | 无分页 | 加 el-pagination |
| Instruments.vue | 无分页 | 加 el-pagination |
| Contracts.vue | 无分页 | 加 el-pagination |
| Tasks.vue (kanban) | 无分页 | 看板保持不分页，但加过滤 |

### 8.3 N+1 优化

**文件**：`backend/src/main/java/com/rms/task/service/ServiceTaskService.java`

`toVO()` 方法当前对每个任务做 4 次 SELECT（customer, instrument, contract, engineer）。改为批量查询：
```java
// 改前：N+1
for (ServiceTask task : tasks) {
    toVO(task);  // 内部 4 次 SELECT
}

// 改后：批量
List<Long> customerIds = tasks.stream().map(ServiceTask::getCustomerId).distinct().toList();
Map<Long, Customer> customerMap = customerMapper.selectBatchIds(customerIds)
    .stream().collect(Collectors.toMap(Customer::getId, Function.identity()));
// 类似处理 instrument, contract, engineer
```

### 8.4 手机端：离线缓存 + 体验优化

#### 8.4.1 离线打卡缓存

**新建文件**：`mobile/src/utils/offline.js`

功能规格：
- 离线时打卡事件缓存到 `uni.setStorageSync('rms.pendingCheckins', [...])`
- 恢复网络后自动同步（监听 `uni.onNetworkStatusChange`）
- 同步时按 `event_time` 排序，不按上传时间
- 每条缓存记录附带 `offline_synced_at` 标记

#### 8.4.2 任务列表体验优化

**改动文件**：`mobile/src/pages/index/index.vue`

- 骨架屏加载优化（当前已有，完善细节）
- 任务卡片增加"紧急度"颜色条（URGENT 红、CRITICAL 橙、NORMAL 灰）
- 状态筛选改为横向滚动 Tab（当前已实现，优化样式）
- 增加"今日任务"快捷筛选

#### 8.4.3 推送通知

**改动文件**：`mobile/src/App.vue` + `mobile/src/manifest.json`

功能规格：
- 使用 uniPush（DCloud 推送服务）
- 派单推送：工程师被派单时收到通知，点击跳转任务详情
- 审批推送：报销/采购被审批时收到通知
- 计划推送：未来 3 天计划提醒

**后端改动**：
- 各业务 Service 在关键节点调用推送接口
- 需要 `engineer` 表存储 `push_client_id`

#### 8.4.4 附件持久化

**改动文件**：`mobile/src/pages/task/detail.vue`

当前问题：照片/签名存储在页面 reactive state，刷新丢失。

改动：
- 附件列表从 `GET /tasks/{id}/attachments` 加载（后端需实现此端点）
- 上传后立即刷新附件列表
- 照片支持删除（`DELETE /tasks/{id}/attachments/{attachmentId}`）

---

## 变更记录

| 日期 | 版本 | 变更 |
|---|---|---|
| 2026-05-08 | v1.0 | 初版，覆盖 8 个阶段 |
| 2026-05-08 | v1.1 | 补全手机端全部功能：TabBar 导航、签到打卡系统、诊断填写、工作日志、报价确认、验收签字、位置上报、报销管理、客户/知识库详情、离线缓存、推送通知 |
