# RMSV2 仪器维修服务管理系统 · 开发文档

- 版本：v1.0（初版）
- 日期：2026-04-17
- 状态：需求与设计定稿中，供开发团队对齐

> **配套模块级规格**：每个功能模块的字段级/接口级/状态机级详细文档见 [`docs/modules/`](modules/00-index.md)，供自动化代码生成与开发对齐意图使用。本文档为总览，模块文档为实现依据。

---

## 一、项目概述

### 1.1 项目名称

RMSV2（Repair Management System V2）——仪器维修服务管理系统。

### 1.2 项目目标（北极星）

**总目标：降低管理成本，实现业务全链路数字化与 AI 原生化。**

四大强需求：

1. 报告全自动化生成（巡检、PM、维修、搬迁、季度、年度）
2. 维保客户扫码一键报修
3. 工程师移动端闭环（拍照、语音、签字）
4. 电子签字替代纸质流转

### 1.3 客户画像

- 主要客户：**政府单位**（质检院、疾控、农科、医院、计量所等）
- 客户特点：数据敏感、流程合规、回款周期长、年度考核需正式报告

### 1.4 系统定位

以**合同 + 服务计划 + 成本核算**为主轴的维修服务管理平台，AI 能力原生嵌入业务各触点。

---

## 二、业务概述

### 2.1 三大业务线

| 业务线 | 说明 | 计费模式 | 关键流程 |
| --- | --- | --- | --- |
| 包年维保 AMC | 合同期内免费维修、定期巡检 N 次、年度 PM 1 次，配件由我方承担（耗材除外） | 按年预收 | 报修/巡检/PM 自动派工 |
| 单次维修 | 非合同客户或合同外项目 | 按次报价 | 报价→审批→执行→验收 |
| 搬迁 | 仪器搬迁项目 | 项目制 | 勘察→方案→拆装→运输→复装→调试→验收 |

### 2.2 合同参数化（全部按合同配置）

- 合同 = 客户 + 起止期 + 金额 + **仪器清单**（多台）
- 每份合同独立配置：巡检频率、PM 频率、响应 SLA、耗材清单（客户自付项）、配件承担规则
- 同客户可有多份并行合同；同合同可覆盖多实验室/站点

### 2.3 核心流程

```text
报修通道
  ├─ 客户小程序扫码（维保客户最主力）
  ├─ 后勤电话/微信接修后录入
  ├─ 工程师现场发现自建
  └─ 系统按计划自动生成（巡检/PM）

任务状态机
  NEW → DISPATCHED → ONSITE → DIAGNOSED → QUOTED(如需) →
  REPAIRING → DONE → VERIFIED → CLOSED

合同内任务 is_free=1，不单独报价；耗材自付项单独计费。
```

---

## 三、组织与角色

### 3.1 角色定义

公司内部仅 3 个角色（简化，适配小规模团队）：

| 角色 | 职责 | 端 |
| --- | --- | --- |
| 老板 BOSS | 战略决策、审批、看板、用户管理 | App + 网页 |
| 工程师 ENGINEER | 现场作业（含外协，通过 is_outsourced 标识） | App + 网页 |
| 后勤 STAFF | 所有内勤（客户录入、合同、派工、库存、开票、回款、排班） | 仅网页 |

客户作为小程序独立身份，不算内部角色。

### 3.2 权限矩阵

| 功能 | 老板 | 后勤 | 工程师 |
| --- | :-: | :-: | :-: |
| 客户档案-查看 | 全部 | 全部 | 仅被派 |
| 客户档案-增删改 | 是 | 是 | — |
| 仪器档案-查看 | 全部 | 全部 | 仅被派 |
| 仪器档案-增改 | 是 | 是 | 现场补录 |
| 二维码打印 | 是 | 是 | — |
| 合同-查看 | 全部 | 全部 | 仅被派相关 |
| 合同-新建/编辑 | 是 | 起草 | — |
| 合同-审批激活 | 是 | — | — |
| 合同-盈亏台账 | 是 | 是 | — |
| 服务计划-查看 | 是 | 是 | 自己 |
| 服务计划-生成/调整 | 是 | 是 | — |
| 任务-新建报修 | 是 | 是 | 是 |
| 任务-派工 | 是 | 是 | — |
| 任务-现场执行 | — | — | 自己 |
| 任务-填报/照片/签到 | — | — | 自己 |
| 任务-生成报告 | — | 是 | 是 |
| 任务-客户签字 | — | — | 现场 |
| 任务-关闭 | 是 | 是 | 自己 |
| 报价-起草 | 是 | 是 | 简易 |
| 报价-审批 | 是 | — | — |
| 配件/耗材-出入库 | 是 | 是 | 领料 |
| 采购申请 | 是 | 是 | — |
| 采购审批 | 是 | — | — |
| 开票 | 是 | 是 | — |
| 回款登记 | 是 | 是 | — |
| 应收账款 | 是 | 是 | — |
| 成本核算 | 是 | 查看 | — |
| 经营看板 | 是 | 有限 | — |
| 合同健康度 | 是 | 是 | — |
| 工程师绩效 | 是 | 是 | 自己 |
| 年度/季度报告生成 | 是 | 是 | — |
| NL2SQL 自然语言查询 | 是 | 限基础表 | — |
| AI 报修 Agent | 是 | 是 | 是 |
| AI 诊断 Agent | 是 | 是 | 是 |
| AI 报告 Agent | 是 | 是 | 是 |
| AI 调度 Agent | 是 | 是 | — |
| AI 年报 Agent | 是 | 是 | — |
| 用户管理 | 是 | 查看 | — |
| 角色/权限配置 | 是 | — | — |
| 数据字典 | 是 | 是 | — |
| 审计日志 | 是 | — | — |
| 系统参数 | 是 | — | — |

外协工程师在 ENGINEER 基础上**禁止**：合同原文、报价金额、内部案例库。

---

## 四、终端架构

### 4.1 五端形态

| 终端 | 使用者 | 技术 | 说明 |
| --- | --- | --- | --- |
| 客户小程序 | 政府客户联系人 | 微信小程序（uni-app 编译） | 扫码报修、查进度、电子签字、看报告 |
| 工程师 App | 自有工程师 | uni-app（iOS/Android 原生壳） | 现场作业主力 |
| 工程师网页 | 自有 + 外协 | uni-app H5 | 内勤补录、外协替代 |
| 老板 App | 老板 | uni-app | 审批、看板 |
| 老板网页 | 老板 | uni-app H5 或 admin-web | 可与后勤网页合并 |
| 后勤网页 | 后勤 | Vue 3 + Element Plus | 独立管理台 |

### 4.2 终端协作

- 客户小程序报修 → 后端服务 → 后勤或 AI 自动派工 → 工程师 App 接单 → 作业完成 → 自动生成报告 → 客户小程序签字 → 归档
- 所有端统一调后端 REST API；消息推送走：微信小程序订阅消息（客户）、App 推送（工程师/老板）、站内消息（后勤）

---

## 五、功能模块

### 5.1 模块清单

1. **客户管理**（通用视角：客户全量资料、联络、应收）
2. **维保客户**（维保视角：合同健康、服务进度、续签预警）
3. **仪器管理**（全局仪器数据库：资产视角、型号聚合、批量操作、二维码、型号主数据）
4. 合同管理
5. 服务计划引擎（巡检/PM 自动铺排）
6. 服务任务中心（维修/巡检/PM/搬迁/耗材统一抽象）
7. 派工与调度
8. 工程师管理（自有+外协）
9. 配件与耗材库存
10. 成本管理（本系统重点）
11. 财务（开票/回款/应收）
12. **仓库采购**（配件/耗材库存 + 工程师链接式采购申请 + 后勤-老板审批流）
13. 报告与报表（含 AI 自动生成）
14. 知识库与诊断助手
15. AI 网关与 6 大 Agent
16. 系统管理（用户/权限/字典/审计）

客户视角存在三个并列入口，服务不同使用场景：

| 入口 | 视角 | 典型用户 |
| --- | --- | --- |
| 客户管理 | 通用资料维护 | 后勤（日常联络、建档） |
| 维保客户 | 合同与维保履约 | 老板（续签决策）、后勤（计划排程） |
| 仪器管理 | 资产全貌与型号知识 | 老板（规模/备件）、后勤（二维码）、AI（型号知识） |

### 5.2 关键模块功能点

#### 客户管理（通用）

- 客户档案（含政府单位信用代码、开票信息、行政级别）
- 站点（实验室/科室，GPS 定位）
- 联系人
- 客户应收账款、历史任务、合同列表汇总
- 客户列表带"仪器数 / 在保 / 过保 / 本月待服务 / 应收"

#### 维保客户（AMC 视角独立页）

列表列（每行一位维保客户）：

- 维保合同号 + 到期剩余天数（带色标）
- 维保仪器数
- 本年度巡检进度（完成/计划，带进度条）
- 本年度 PM 进度（完成/计划，带进度条）
- 近 3 月维修次数
- **合同金额 / 已发生成本**（进度条，超 85% 告警红）
- **AI 预测毛利率 + 预测毛利金额**（色标：负红/低黄/正绿）
- 客户整体健康度

点击进入维保详情页，含：

- 维保合同概览卡（合同号、起止、剩余天数、仪器数、服务进度、合同成本占比）
- 该客户所有维保仪器清单：维保状态、本年度巡检/PM 进度、下次巡检/PM 日期、近 3 月维修数、健康度
- **成本总览**（合同金额、已发生成本、AI 预测年末成本、预计毛利、成本节奏 vs 时间进度，含成本预警）
- **成本结构**（配件我方承担 / 工时 / 差旅 / 外协 / 耗材，金额 + 占比进度条）
- **月度成本趋势**（已发生柱 + AI 预测柱，斜纹区分）
- **按仪器成本分摊**（TOP 烧钱仪器：配件、工时、合计、占比）
- **工程师工时投入**（含外协标签，任务数、工时、单价、成本汇总）
- 维保服务时间线（近 30 天服务流）
- AI 维保建议（重点关注 + 优化机会）
- 季度维保报告列表（历史报告 + 即将自动生成的草稿）

#### 仪器管理（全局数据库）

- 跨客户的全局仪器列表（列：品牌/型号/SN/所属客户/站点/在保状态/健康度/累计维修/最近服务/二维码状态）
- 筛选：品牌、类别、客户、在保状态、健康度
- **每台仪器唯一二维码**（扫码报修入口），支持批量打印
- 铭牌照片 OCR 辅助建档
- 顶部汇总：仪器总数 / 在保 / 过保 / 未贴二维码
- 品牌分布（带型号级故障率）
- 类别分布
- AI 型号级洞察：高故障型号、备件建议
- 批量操作：导出、批量打印二维码、批量导入
- **型号主数据（knowledge 联动）**：同型号的标准巡检项、PM 项、案例数、手册；诊断 Agent 优先检索此处

#### 合同管理

- 三类合同模板（AMC / 单次维修 / 搬迁）
- 合同仪器清单（N 台）
- SLA 条款子表
- 耗材清单子表
- 配件承担规则
- 合同成本台账（实时）
- 合同盈亏预警
- 到期续签提醒

#### 服务计划引擎

- 合同激活后按配置自动铺全年巡检/PM 计划
- 月/周/日历视图
- 日历单元格显示：客户简称、任务类型、**执行工程师名字**（含外协/多人协作）
- 可按"工程师维度"切换视图（一行一人，看每人日程）
- AI 路线合并建议（同客户多仪器、同片区多客户）
- 超期未执行预警

#### 服务任务中心

- 任务类型：REPAIR / INSPECTION / PM / RELOCATION / CONSUMABLE
- 来源：CUSTOMER（扫码/电话）/ PLAN（自动）/ PROACTIVE / QR
- 状态机 8 段
- 多工程师协作（task_engineer 多对多）
- 现场工作流：签到→诊断→配件→工作→离场→签字→关闭
- 每一笔自动归成本

#### 成本管理（重点）

见下文专章"第九章"。

#### 仓库采购

**库存模块**：

- 配件库存（SKU 主档 + 安全库存 + 平均成本 + 总值）
- 耗材库存
- 出入库流水（每笔关联任务或采购单，自动标成本归属）
- 低于安全库存预警
- AI 补货建议（按历史消耗速度 + 在管仪器数量预测）

**采购申请流程**（工程师起单 → 后勤审核 → 老板审批 → 后勤采购 → 到货入库）：

1. 工程师在 App **粘贴淘宝/咸鱼/京东链接** → AI 自动解析商品标题/价格/卖家/商品图
2. 可一份申请包含多件商品（可来自不同平台、不同卖家）
3. 工程师补充：关联任务（可选）、采购原因、紧急度、数量、备注、现场拍照
4. 提交 → 状态 `PENDING_REVIEW`
5. 后勤复核（检查是否重复申请、合并同类）→ `PENDING_APPROVAL`
6. 老板审批（App 推送）→ `APPROVED` 或 `REJECTED`
7. 后勤执行实际采购（可能合并多份申请、替换更优卖家）→ `PURCHASING`
8. 到货登记 → `ARRIVED`
9. 入库（写 inventory_flow、更新 parts 主档）→ `STOCKED`

**链接解析能力**：

- 淘宝：解析商品标题、价格、卖家店铺、评分、主图
- 咸鱼：解析商品描述、卖家昵称、挂出价、商品图
- 京东：商品页解析
- 兜底：若解析失败，工程师手动填字段 + 上传截图
- 内部服务化：后端统一解析 API，支持反爬失败的重试与降级

#### 报告与报表

- 任务级报告：维修服务报告 / 巡检报告 / PM 报告 / 搬迁验收报告
- 周期级报告：月报 / 季报 / 半年报 / 年报（按合同 `report_cycle` 配置）
- AI 一键起草 + 自动排版 + PDF 导出
- 季度末自动触发所有有效合同的季报草稿
- 经营看板（老板）、运营看板（后勤）、个人看板（工程师）
- NL2SQL 自然语言查报表

---

## 六、数据模型

### 6.1 ER 概览

```text
Customer
  └─ CustomerContact
  └─ CustomerSite
        └─ Instrument ─(M:N via ContractInstrument)─ Contract
                                                       ├─ ContractSLA
                                                       ├─ ContractConsumable
                                                       └─ ContractPartsPolicy

ServiceTask  ──FK─ Contract / Customer / Site / Instrument / Engineer(主)
  ├─ TaskEngineer (多工程师)
  ├─ TaskDiagnosis
  ├─ TaskPartsUsage
  ├─ TaskTimesheet (工时事件流水)
  ├─ TaskExpense (差旅)
  ├─ TaskWorklog (照片/视频/语音)
  ├─ TaskAcceptance (验收+签字)
  └─ TaskCostSummary (成本汇总快照)

ServicePlan ── Contract / Instrument → 生成 ServiceTask

Engineer ── User
  └─ EngineerRate (历史单价)
  └─ EngineerSchedule

Parts → Inventory → InventoryFlow(FK TaskId)
Consumable

Invoice / Payment → Contract / Customer

KnowledgeDoc (含 CASE 自动沉淀)

AuditLog / AiLog
```

### 6.2 完整 DDL（MySQL 8）

```sql
-- ========== 1. 组织与用户 ==========
CREATE TABLE org_department (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  parent_id     BIGINT,
  name          VARCHAR(100) NOT NULL,
  region        VARCHAR(50),
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE sys_user (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  username      VARCHAR(50) UNIQUE NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  real_name     VARCHAR(50),
  phone         VARCHAR(20),
  email         VARCHAR(100),
  dept_id       BIGINT,
  status        TINYINT DEFAULT 1,
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE sys_role (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  code          VARCHAR(50) UNIQUE,   -- BOSS / STAFF / ENGINEER / CUSTOMER
  name          VARCHAR(50)
);

CREATE TABLE sys_user_role (
  user_id BIGINT, role_id BIGINT, PRIMARY KEY(user_id,role_id)
);

-- ========== 2. 客户与仪器 ==========
CREATE TABLE customer (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  name            VARCHAR(200) NOT NULL,
  credit_code     VARCHAR(50),
  customer_level  VARCHAR(20),
  region          VARCHAR(50),
  invoice_title   VARCHAR(200),
  invoice_bank    VARCHAR(200),
  invoice_account VARCHAR(50),
  remark          TEXT,
  created_at      DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE customer_contact (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  customer_id BIGINT NOT NULL,
  name        VARCHAR(50),
  position    VARCHAR(50),
  phone       VARCHAR(20),
  email       VARCHAR(100),
  wx_openid   VARCHAR(100),
  is_primary  TINYINT DEFAULT 0
);

CREATE TABLE customer_site (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  customer_id BIGINT NOT NULL,
  name        VARCHAR(100),
  address     VARCHAR(300),
  contact_id  BIGINT,
  access_note TEXT,
  lng         DECIMAL(10,6),
  lat         DECIMAL(10,6)
);

CREATE TABLE instrument (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  qr_code          VARCHAR(64) UNIQUE NOT NULL,
  customer_id      BIGINT NOT NULL,
  site_id          BIGINT,
  brand            VARCHAR(100),
  model            VARCHAR(100),
  serial_no        VARCHAR(100),
  category         VARCHAR(50),
  manufacture_date DATE,
  purchase_date    DATE,
  asset_no         VARCHAR(100),
  warranty_status  VARCHAR(20),
  health_score     INT DEFAULT 100,
  status           TINYINT DEFAULT 1,
  remark           TEXT,
  created_at       DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_cust (customer_id), INDEX idx_site (site_id)
);

CREATE TABLE instrument_file (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  instrument_id BIGINT NOT NULL,
  file_type     VARCHAR(30),
  file_url      VARCHAR(500),
  uploaded_by   BIGINT,
  uploaded_at   DATETIME DEFAULT CURRENT_TIMESTAMP
);

-- ========== 3. 合同 ==========
CREATE TABLE contract (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_no     VARCHAR(50) UNIQUE NOT NULL,
  customer_id     BIGINT NOT NULL,
  contract_type   VARCHAR(20) NOT NULL,  -- AMC / REPAIR / RELOCATION
  start_date      DATE,
  end_date        DATE,
  amount          DECIMAL(14,2),
  payment_terms   VARCHAR(200),
  status          VARCHAR(20),           -- DRAFT/ACTIVE/EXPIRED/TERMINATED
  report_cycle    VARCHAR(20) DEFAULT 'QUARTERLY',
  signed_file_url VARCHAR(500),
  tender_file_url VARCHAR(500),
  remark          TEXT,
  created_by      BIGINT,
  created_at      DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE contract_instrument (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id     BIGINT NOT NULL,
  instrument_id   BIGINT NOT NULL,
  inspection_freq INT,
  pm_freq         INT,
  parts_policy    VARCHAR(20),           -- FULL / LIMIT_AMOUNT / EXCLUDE_LIST
  parts_limit     DECIMAL(14,2),
  remark          TEXT,
  UNIQUE KEY uk_contract_inst (contract_id, instrument_id)
);

CREATE TABLE contract_sla (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id       BIGINT NOT NULL,
  response_hours    INT,
  arrive_hours      INT,
  fix_hours         INT,
  priority          VARCHAR(20)
);

CREATE TABLE contract_consumable (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id  BIGINT NOT NULL,
  name         VARCHAR(100),
  spec         VARCHAR(100),
  unit         VARCHAR(20),
  unit_price   DECIMAL(10,2),
  yearly_quota INT
);

-- ========== 4. 服务任务 ==========
CREATE TABLE service_task (
  id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_no             VARCHAR(30) UNIQUE NOT NULL,
  task_type           VARCHAR(20) NOT NULL,
  source              VARCHAR(20),
  contract_id         BIGINT,
  customer_id         BIGINT,
  site_id             BIGINT,
  instrument_id       BIGINT,
  fault_desc          TEXT,
  priority            VARCHAR(20),
  sla_deadline        DATETIME,
  expected_arrive     DATETIME,
  status              VARCHAR(20),
  primary_engineer_id BIGINT,
  created_by          BIGINT,
  created_at          DATETIME DEFAULT CURRENT_TIMESTAMP,
  arrived_at          DATETIME,
  finished_at         DATETIME,
  closed_at           DATETIME,
  is_free             TINYINT DEFAULT 0,
  total_cost          DECIMAL(14,2) DEFAULT 0,
  remark              TEXT,
  INDEX idx_status (status), INDEX idx_contract (contract_id),
  INDEX idx_engineer (primary_engineer_id), INDEX idx_inst (instrument_id)
);

CREATE TABLE task_engineer (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id       BIGINT NOT NULL,
  engineer_id   BIGINT NOT NULL,
  role          VARCHAR(20),          -- LEAD / ASSIST / HANDOVER
  joined_at     DATETIME,
  left_at       DATETIME,
  remark        VARCHAR(200),
  UNIQUE KEY uk_task_eng (task_id, engineer_id)
);

CREATE TABLE task_diagnosis (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id       BIGINT NOT NULL UNIQUE,
  symptom       TEXT,
  ai_suggestion JSON,
  final_cause   TEXT,
  solution      TEXT,
  diagnosed_by  BIGINT,
  diagnosed_at  DATETIME
);

CREATE TABLE task_parts_usage (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id    BIGINT NOT NULL,
  parts_id   BIGINT,
  parts_name VARCHAR(100),
  qty        DECIMAL(10,2),
  unit_cost  DECIMAL(10,2),
  cost_owner VARCHAR(20),          -- CONTRACT / CUSTOMER
  remark     VARCHAR(200),
  used_at    DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE task_timesheet (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id     BIGINT NOT NULL,
  engineer_id BIGINT NOT NULL,
  event_type  VARCHAR(20),         -- DEPART / ARRIVE / START_WORK / PAUSE / RESUME / LEAVE / RETURN
  event_time  DATETIME,
  lng         DECIMAL(10,6),
  lat         DECIMAL(10,6),
  photo_url   VARCHAR(500),
  source      VARCHAR(20),         -- APP / MANUAL
  INDEX idx_task_eng (task_id, engineer_id, event_time)
);

CREATE TABLE task_expense (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id      BIGINT NOT NULL,
  engineer_id  BIGINT,
  expense_type VARCHAR(20),        -- TRANSPORT / MEAL / LODGING / TOLL / PARKING / OTHER
  amount       DECIMAL(10,2),
  occurred_on  DATE,
  invoice_url  VARCHAR(500),
  approval     VARCHAR(20),        -- PENDING / APPROVED / REJECTED
  approver_id  BIGINT,
  remark       VARCHAR(300),
  created_at   DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE task_worklog (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id    BIGINT NOT NULL,
  log_type   VARCHAR(20),          -- PHOTO / VIDEO / VOICE / TEXT / CHECKIN
  content    TEXT,
  file_url   VARCHAR(500),
  lng        DECIMAL(10,6), lat DECIMAL(10,6),
  created_by BIGINT,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE task_acceptance (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id         BIGINT NOT NULL UNIQUE,
  customer_signer VARCHAR(50),
  signature_url   VARCHAR(500),
  signed_at       DATETIME,
  rating          INT,
  comment         TEXT,
  report_url      VARCHAR(500)
);

CREATE TABLE task_cost_summary (
  task_id             BIGINT PRIMARY KEY,
  labor_cost          DECIMAL(14,2) DEFAULT 0,
  outsource_cost      DECIMAL(14,2) DEFAULT 0,
  parts_cost_bear     DECIMAL(14,2) DEFAULT 0,
  parts_cost_billable DECIMAL(14,2) DEFAULT 0,
  consumable_cost     DECIMAL(14,2) DEFAULT 0,
  expense_cost        DECIMAL(14,2) DEFAULT 0,
  total_cost          DECIMAL(14,2) DEFAULT 0,
  revenue             DECIMAL(14,2) DEFAULT 0,
  gross_profit        DECIMAL(14,2) DEFAULT 0,
  total_hours         DECIMAL(10,2) DEFAULT 0,
  engineer_count      INT DEFAULT 0,
  updated_at          DATETIME
);

-- ========== 5. 服务计划 ==========
CREATE TABLE service_plan (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id   BIGINT NOT NULL,
  instrument_id BIGINT NOT NULL,
  plan_type     VARCHAR(20),        -- INSPECTION / PM
  planned_date  DATE,
  status        VARCHAR(20),        -- PENDING / GENERATED / DONE / SKIPPED
  task_id       BIGINT,
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_plan_date (planned_date, status)
);

-- ========== 6. 工程师 ==========
CREATE TABLE engineer (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id           BIGINT UNIQUE,
  is_outsourced     TINYINT DEFAULT 0,
  outsource_company VARCHAR(200),
  region            VARCHAR(50),
  skills            JSON,
  certifications    JSON,
  status            VARCHAR(20),     -- AVAILABLE / BUSY / OFFDUTY
  lng DECIMAL(10,6), lat DECIMAL(10,6),
  last_location_time DATETIME
);

CREATE TABLE engineer_rate (
  id             BIGINT PRIMARY KEY AUTO_INCREMENT,
  engineer_id    BIGINT NOT NULL,
  hourly_rate    DECIMAL(10,2),
  effective_from DATE,
  effective_to   DATE
);

CREATE TABLE engineer_schedule (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  engineer_id BIGINT NOT NULL,
  date        DATE,
  time_slot   VARCHAR(20),           -- AM / PM / FULL
  task_id     BIGINT,
  note        VARCHAR(200)
);

-- ========== 7. 库存 ==========
CREATE TABLE parts (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  sku          VARCHAR(50) UNIQUE,
  name         VARCHAR(200),
  brand        VARCHAR(100),
  category     VARCHAR(50),
  unit         VARCHAR(20),
  safety_stock INT DEFAULT 0,
  remark       TEXT
);

CREATE TABLE inventory (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  parts_id   BIGINT NOT NULL,
  warehouse  VARCHAR(50),
  qty        DECIMAL(10,2),
  avg_cost   DECIMAL(10,2),
  updated_at DATETIME
);

CREATE TABLE inventory_flow (
  id                   BIGINT PRIMARY KEY AUTO_INCREMENT,
  parts_id             BIGINT NOT NULL,
  flow_type            VARCHAR(20),            -- IN / OUT / ADJUST
  qty                  DECIMAL(10,2),
  unit_price           DECIMAL(10,2),
  task_id              BIGINT,                 -- 出库关联任务
  purchase_request_id  BIGINT,                 -- 入库关联采购申请
  cost_owner           VARCHAR(20),            -- CONTRACT / CUSTOMER / PURCHASE / ADJUST
  operator             BIGINT,
  created_at           DATETIME DEFAULT CURRENT_TIMESTAMP
);

-- 采购申请主表
CREATE TABLE purchase_request (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  request_no      VARCHAR(30) UNIQUE NOT NULL,
  applicant_id    BIGINT NOT NULL,          -- 申请人（通常工程师）
  task_id         BIGINT,                   -- 可选关联任务
  req_type        VARCHAR(20),              -- PARTS / CONSUMABLE / TOOL / OTHER
  priority        VARCHAR(20),              -- URGENT / NORMAL
  reason          TEXT,
  total_estimated DECIMAL(14,2),
  total_actual    DECIMAL(14,2),
  status          VARCHAR(30),              -- PENDING_REVIEW / PENDING_APPROVAL / APPROVED / REJECTED / PURCHASING / ARRIVED / STOCKED / CANCELLED
  created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
  reviewed_by     BIGINT,
  reviewed_at     DATETIME,
  approved_by     BIGINT,
  approved_at     DATETIME,
  purchased_by    BIGINT,
  purchased_at    DATETIME,
  stocked_at      DATETIME,
  remark          TEXT
);

-- 采购申请明细（一申请多商品，每件可来自不同平台/链接）
CREATE TABLE purchase_request_item (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  request_id      BIGINT NOT NULL,
  name            VARCHAR(200),
  spec            VARCHAR(200),
  qty             DECIMAL(10,2),
  unit            VARCHAR(20),
  est_unit_price  DECIMAL(10,2),
  actual_unit_price DECIMAL(10,2),
  -- 外部链接信息
  source_platform VARCHAR(20),              -- TAOBAO / XIANYU / JD / PDD / OFFLINE / OTHER
  source_url      VARCHAR(800),
  source_title    VARCHAR(500),             -- AI 解析的商品标题
  source_price    DECIMAL(10,2),            -- AI 解析的价格
  seller_name     VARCHAR(200),
  seller_rating   VARCHAR(20),
  photo_urls      JSON,                     -- 工程师拍的照片
  remark          VARCHAR(300),
  -- 入库回填
  parts_id        BIGINT,                   -- 入库后关联到 parts 主档（可能新建）
  received_qty    DECIMAL(10,2) DEFAULT 0
);

-- 审批流水
CREATE TABLE purchase_request_approval (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  request_id   BIGINT NOT NULL,
  actor_id     BIGINT,
  actor_role   VARCHAR(20),              -- STAFF(后勤复核) / BOSS(老板审批)
  action       VARCHAR(20),              -- REVIEW / APPROVE / REJECT / PURCHASE / ARRIVE / STOCK / CANCEL
  comment      TEXT,
  acted_at     DATETIME DEFAULT CURRENT_TIMESTAMP
);

-- ========== 8. 财务 ==========
CREATE TABLE invoice (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  invoice_no   VARCHAR(50),
  customer_id  BIGINT,
  contract_id  BIGINT,
  invoice_type VARCHAR(20),           -- SPECIAL / NORMAL
  amount       DECIMAL(14,2),
  tax_rate     DECIMAL(5,2),
  status       VARCHAR(20),
  issued_at    DATETIME,
  file_url     VARCHAR(500)
);

CREATE TABLE payment (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  customer_id BIGINT,
  contract_id BIGINT,
  invoice_id  BIGINT,
  amount      DECIMAL(14,2),
  paid_date   DATE,
  method      VARCHAR(20),
  remark      TEXT
);

-- ========== 9. 报告 ==========
CREATE TABLE periodic_report (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id  BIGINT NOT NULL,
  cycle_type   VARCHAR(20),           -- MONTHLY / QUARTERLY / SEMI_ANNUAL / ANNUAL / CUSTOM
  period_start DATE,
  period_end   DATE,
  status       VARCHAR(20),           -- DRAFT / REVIEWED / SENT
  report_url   VARCHAR(500),
  generated_at DATETIME,
  reviewed_by  BIGINT,
  sent_at      DATETIME
);

-- ========== 10. AI 与知识库 ==========
CREATE TABLE knowledge_doc (
  id             BIGINT PRIMARY KEY AUTO_INCREMENT,
  doc_type       VARCHAR(20),         -- MANUAL / SOP / CASE / EXPERT
  title          VARCHAR(300),
  brand          VARCHAR(100),
  model          VARCHAR(100),
  content        LONGTEXT,
  file_url       VARCHAR(500),
  source_task_id BIGINT,
  quality_score  INT DEFAULT 50,
  is_featured    TINYINT DEFAULT 0,
  verified_by    BIGINT,
  verified_at    DATETIME,
  indexed        TINYINT DEFAULT 0,
  created_at     DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ai_log (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  agent_name VARCHAR(50),
  user_id    BIGINT,
  task_id    BIGINT,
  prompt     TEXT,
  response   TEXT,
  tokens     INT,
  latency_ms INT,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

-- ========== 11. 审计 ==========
CREATE TABLE audit_log (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id     BIGINT,
  action      VARCHAR(50),
  target_type VARCHAR(50),
  target_id   BIGINT,
  before_val  JSON,
  after_val   JSON,
  ip          VARCHAR(50),
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP
);
```

---

## 七、业务流程详解

### 7.1 包年维保 AMC 流程

```text
销售谈单 → 后勤起草合同（仪器清单/SLA/耗材/配件）→ 老板审批 → 签订
  → 系统自动生成全年巡检/PM 计划
  → 每次到期前 3 天通知后勤预派
  → 执行任务 → 自动归成本 → 关闭
  → 每季度末 AI 自动生成季报草稿 → 老板审阅 → 推送客户
  → 合同到期前 60 天自动发起续签提醒 + 续签盈亏测算
```

### 7.2 单次维修流程

```text
报修入口（小程序/电话）→ 录入任务 → 诊断 → 报价（AI 参考历史）
  → 审批 → 客户确认 → 派工 → 执行 → 验收签字
  → 自动生成维修服务报告 → 开票 → 回款
```

### 7.3 搬迁项目流程

```text
询单 → 勘察（拍照、环境、风险评估）→ 方案与报价 → 合同
  → 拆机（断电记录、清单签收）→ 运输（GPS/温震）→ 复装调试
  → 性能验证 → 客户签字 → 结算
```

### 7.4 扫码报修流程（客户端核心）

```text
客户打开微信扫一扫（或长按识别小程序码）
  → 进入小程序（自动定位到该仪器）
  → 显示：仪器型号/合同状态/SLA承诺
  → [一键报修] 语音描述故障 或 拍照 或 文字
  → AI 反问补全关键字段
  → 提交 → 后端匹配合同 → 生成 is_free 任务
  → AI 诊断 Agent 初步预判推送给工程师
  → 派工成功 → 客户收到订阅消息"工程师已出发"
  → 过程中"已到场""维修完成"分阶段推送
  → 完工 → 客户小程序收到报告 + 签字链接
  → 签字后任务关闭
```

### 7.5 成本归集流程

```text
工程师 App
  [出发] [到场] [开始] [暂停] [继续] [离场] [返回]
     │     │     │     │     │     │     │
     └─────┴─────┴─────┴─────┴─────┴─────┘
            task_timesheet 自动记录事件 + GPS
                │
                ▼
     工时计算: 在途 + 现场 + 实际工作
                │
                ▼
  task_parts_usage ← 配件出库（自动带成本，标 cost_owner）
  task_expense     ← 差旅报销（带发票）
                │
                ▼
          task_cost_summary（汇总快照，每次关键动作触发刷新）
                │
                ├─→ 任务成本台账页
                ├─→ 合同成本台账（所有关联任务聚合）
                └─→ 老板看板实时
```

### 7.6 采购申请流程（链接式）

```text
工程师 App
  [新建采购申请]
      │
      ▼
┌─────────────────────────────────┐
│ 填写采购原因 + 紧急度 + 关联任务 │
└─────────────────────────────────┘
      │
      ▼
  粘贴淘宝/咸鱼/京东链接
      │
      ▼
┌─────────────────────────────────┐
│ AI 解析链接 (后端服务化)          │
│  → 商品标题 / 价格 / 卖家 / 图片  │
└─────────────────────────────────┘
      │
      ▼
  工程师确认 + 填写数量 + 拍现场照片
      │
      ▼ 可继续加商品（多件/多平台）
      │
      ▼
  提交 → PENDING_REVIEW
      │
      ▼
┌─────────────────────────────────┐
│ 后勤网页审核                     │
│  - 检查是否重复、是否合理         │
│  - 可合并同类申请                │
└─────────────────────────────────┘
      │
      ▼
  PENDING_APPROVAL → 老板 App 推送
      │
      ▼
┌─────────────────────────────────┐
│ 老板审批                         │
│  - 批准 → APPROVED              │
│  - 拒绝 → REJECTED (退回)       │
└─────────────────────────────────┘
      │
      ▼
┌─────────────────────────────────┐
│ 后勤实际采购                     │
│  - 下单、登记实际价格            │
│  - 可替换更优卖家                │
│  - 状态 PURCHASING              │
└─────────────────────────────────┘
      │
      ▼
  到货登记 → ARRIVED
      │
      ▼
  入库 (写 inventory_flow)
  → STOCKED
  → parts 主档自动新建或增量
```

### 7.7 报告自动生成流程

```text
触发：任务关闭 / 手动点击 / 定时周期
  │
  ▼
Report Agent
  1. 按报告类型选模板
  2. 数据收集（任务/配件/照片/签字/工时/差旅/对比历史）
  3. LLM 起草正文（分章节）
  4. 图表服务生成统计图（matplotlib）
  5. 组装 PDF（wkhtmltopdf 或 weasyprint）
  6. 归档 → MinIO → 回写 URL
  7. 推送相关人（客户小程序/老板 App/邮件）
```

---

## 八、AI 能力设计

### 8.1 总体架构

```text
┌──────────────────────────────────────────────────────┐
│  各端应用层（嵌入 AI 触点）                            │
├──────────────────────────────────────────────────────┤
│  AI 网关（统一入口 / 鉴权 / 限流 / 日志 ai_log）       │
├──────────────────────────────────────────────────────┤
│  Agent 层                                            │
│  ├─ 报修 Agent                                       │
│  ├─ 诊断 Agent（RAG）                                │
│  ├─ 报告 Agent（任务级 / 周期级）                    │
│  ├─ 调度 Agent                                       │
│  ├─ 年报 Agent                                       │
│  └─ NL2SQL Agent                                     │
├──────────────────────────────────────────────────────┤
│  共享能力                                             │
│  ├─ LLM: Qwen2.5-32B-Instruct (vLLM)                 │
│  ├─ 多模态: Qwen2.5-VL-7B                            │
│  ├─ Embedding: bge-large-zh-v1.5                     │
│  ├─ 向量库: Milvus                                   │
│  ├─ OCR: PaddleOCR                                   │
│  ├─ ASR: FunASR                                      │
│  └─ 编排: LangGraph                                  │
└──────────────────────────────────────────────────────┘
```

### 8.2 六大 Agent 详解

#### 报修 Agent

- 输入：扫码 ID + 自然语言/语音/图片
- 步骤：识别仪器 → ASR/抽取 → 查合同 → 反问补全 → 建任务草稿 → 调诊断 Agent 预判
- 输出：任务号、预计到场、预诊断

#### 诊断 Agent（RAG）

- 输入：仪器ID + 故障现象 + 图片
- 多路召回：历史工单案例 / 厂商手册切片 / 专家经验卡
- Rerank 取 TOP12 → LLM 推理 → 输出 TOP3 原因+配件+工时
- 工程师最终结论写回 → 回流知识库（关闭任务后）

#### 报告 Agent

- 任务级：REPAIR / INSPECTION / PM / RELOCATION
- 周期级：MONTHLY / QUARTERLY / SEMI_ANNUAL / ANNUAL
- 自定义：CUSTOM（任意时间段）
- 按 `contract.report_cycle` 自动定时触发

#### 调度 Agent

- 打分：SLA紧急度×0.3 + 距离×0.25 + 负荷×0.25 + 技能匹配×0.2 − 最近故障率惩罚
- 输出 TOP3 推荐 + 理由

#### 年报 Agent

- 本年度多章节报告 + 去年同期对比 + 统计图

#### NL2SQL Agent

- 意图解析 + schema 白名单校验 + SQL 生成 + 可视化

### 8.3 知识库

**来源**：

1. 已关闭任务（自动沉淀为 CASE）
2. 厂商手册（手动上传切片）
3. SOP（内部规范）
4. 专家经验卡（老师傅录入，高权重）

**沉淀流水**：

```text
任务关闭 → 抽取字段 → 客户脱敏 → 向量化(bge-large-zh) → Milvus → knowledge_doc
准入：已签字 + 评分≥3星
去重：同型号+同故障码+近似方案保留最新
加权：is_featured=1 的案例检索权重 ×2
```

### 8.4 模型与服务选型

| 能力 | 开源方案 | 备注 |
| --- | --- | --- |
| 文本 LLM | Qwen2.5-32B-Instruct | 中文强、函数调用好 |
| 多模态 | Qwen2.5-VL-7B | 铭牌/故障图识别 |
| Embedding | bge-large-zh-v1.5 | 中文检索效果最佳 |
| OCR | PaddleOCR | 离线、国产 |
| ASR | FunASR | 中文语音 |
| 推理框架 | vLLM | 高吞吐 |
| 向量库 | Milvus | 性能最优 |
| Agent 编排 | LangGraph | 控制多步流程 |

---

## 九、成本管理子系统（重点）

### 9.1 成本构成

1. **工时成本**：自有（内部单价）+ 外协（结算单价）
2. **配件成本**：我方承担 vs 客户自付
3. **耗材成本**：按合同耗材清单自付/赠送
4. **差旅费用**：交通/食宿/路桥/停车（需票据，可审批）
5. **外协结算**：按任务、按工时或包干
6. **其他**：设备租借、第三方服务

### 9.2 工时自动归集

事件流：DEPART → ARRIVE → START_WORK → PAUSE/RESUME → LEAVE → RETURN

```text
在途时长 = (ARRIVE - DEPART) + (RETURN - LEAVE)
现场时长 = LEAVE - ARRIVE
实际工作 = Σ(PAUSE/RESUME 之间的工作段)
工时成本 = 实际工作 × engineer_rate（按事件发生时间取生效单价）
```

### 9.3 成本台账视图

**任务成本台账**（每个任务详情页）：

- 工时成本明细（按工程师拆分）
- 配件成本（我方承担 / 客户自付分列）
- 耗材、差旅、外协
- 我方总支出 / 可计费收入 / 毛利

**合同成本台账**（合同详情页）：

- 所有关联任务成本聚合
- 时间曲线、工程师投入分布、配件 TOP
- 已发生 vs 预算余量
- 预计年末总成本 / 预测毛利率

**老板经营看板**：

- 进行中项目实时成本
- 本月工程师利用率
- 亏损/接近亏损合同
- 单任务成本 TOP10

---

## 十、用户界面规范

本章描述 Web 管理台与移动端的所有页面结构、字段、交互。**可交互原型**位于 `prototype/index.html`（单文件 HTML + CDN Vue 3 + Element Plus），双击可在浏览器打开作为视觉参照。

### 10.1 菜单结构

后勤/老板 Web 管理台左侧菜单分为 4 组：

```text
工作台
── 客户与资产 ──
  维保客户        （主营业务视图，最高频）
  客户管理
  仪器管理
  合同管理
── 业务执行 ──
  服务任务
  服务日历
  仓库采购
── 报告 ──
  报告中心
── 移动端预览 ──（原型专用，正式系统中为独立 App/小程序）
  工程师端预览
  客户小程序预览
```

分组原则：

- **工作台** 独立置顶（入口）
- **客户与资产** 是主档数据（创建一次、长期使用）
- **业务执行** 是日常高频操作
- **报告** 是自动产物与输出
- **移动端预览** 在正式系统中不出现（分别是 App / 微信小程序）

### 10.2 工作台

用途：老板视角的首屏，一眼看懂经营全貌。

**顶部四卡 KPI**：

- 本月服务任务数 + 环比
- SLA 达成率 + 目标
- 本月应收 + 逾期金额（红标）
- 进行中任务实时成本

**主体区（两列）**：

左卡"合同健康度"（AI）：表格列出合同、状态（正常/预警/亏损）、已发生、合同额、AI 预测毛利。

右卡"今日待办"：SLA 即将超时、待派工、待审报价、本周巡检/PM、待审差旅报销。

**底部"AI 经营助手"**：自然语言问答示例（如"上月配件成本超预算的合同有哪些"），演示 NL2SQL 能力。

**右上角"AI 助手"按钮**：打开右侧抽屉，支持任意提问。

### 10.3 维保客户（核心页面）

#### 10.3.1 列表页

**顶部四卡**：维保客户数 / 维保仪器总数 / 本月到期合同 / SLA 达成率。

**筛选栏**：搜索客户/合同号、区域、合同状态、健康度；右侧按钮"导出""打印仪器二维码"。

**主表列**（逐列）：

| 列 | 显示内容 |
| --- | --- |
| 客户名称 | 文字 |
| 维保合同号 | 合同编号 |
| 合同到期 | 日期 + "剩 X 天"色标（≤60 红/≤180 橙/其他绿） |
| 维保仪器 | 数量 |
| 本年度巡检 | 进度条 + "已完成/计划" |
| 本年度 PM | 进度条 + "已完成/计划" |
| 近 3 月维修 | 数量色标（≥6 红/≥3 橙/其他绿） |
| 合同 / 已发生 | "¥X.X万 / ¥X万" + 进度条（超 85% 红） |
| AI 预测毛利 | 百分数 + 金额，色标（负红/<10%黄/其他绿） |
| 健康度 | 数值色标 |

**AI 维保风险提示卡**：合同亏损 + 续签建议、巡检进度滞后预警、健康度下降预警。

#### 10.3.2 详情页

**顶部四卡**：合同号+剩余天数 / 维保仪器数+分类 / 本年度服务进度 / 合同成本占比。

**维保仪器清单**（主列表）：

| 列 | 说明 |
| --- | --- |
| 仪器 | 品牌/型号 + SN（小字） |
| 站点 | |
| 维保状态 | 在保 / 即将过保 / 已过保（色标） |
| 本年度巡检 | 进度条 |
| 下次巡检 | 日期（≤7 天红字） |
| 本年度 PM | 进度条，完成则打绿 ✓ |
| 下次 PM | 日期 |
| 近 3 月维修 | 数量色标 |
| 健康度 | 色标 |
| 操作 | 详情 / 报修 |

**成本台账区（三卡，左→右）**：

1. **成本总览**：合同金额、已发生、占比进度条、成本节奏 vs 时间进度、AI 预测年末成本、预计毛利、单台仪器年均成本、成本预警列表
2. **成本结构**：配件（我方承担）/ 工时 / 差旅 / 外协 / 耗材，每项金额+占比进度条，不同颜色，底部"我方总支出"合计
3. **月度成本趋势**：柱状图，1-12 月，AI 预测月份用斜纹区分；底部图例

**成本明细区（两卡）**：

1. **按仪器成本分摊**：按合计金额倒序，列：仪器+SN+站点、维修次数、配件、工时、合计（≥5000 红字）、占比（进度条）
2. **工程师工时投入**：工程师（外协带紫标）、任务数、工时、单价、成本；底部"工时合计"

**底部两卡**：维保服务时间线（近 30 天） + AI 维保建议（重点关注 + 优化机会）。

**季度维保报告卡**：历史季报列表 + 下季草稿状态。

### 10.4 客户管理

**列表页**：搜索、新增客户；表列——客户名、区域、仪器数、在保/过保色标、有效合同、本月待服务、应收。

**详情页（多 Tab）**：

- 基本信息（信用代码、级别、开票信息、历年合同总额）
- 站点（5 列表：站点、地址、联系人、仪器数）
- 联系人
- **仪器清单主 Tab**（详见 10.5 中的"按客户筛选视图"）
- 合同（列表）
- 历史任务
- 应收账款（账龄）

### 10.5 仪器管理（全局数据库）

**顶部四卡**：仪器总数 / 在保 / 已过保 / 未贴二维码。

**分布分析三列**：

1. **品牌分布 TOP**：每行品牌名、数量、故障率（≥8% 红色条）
2. **类别分布**：色谱/光谱/质谱/天平/电化学/其他
3. **AI 型号级洞察**：高故障型号、备件建议

**主列表**：

- 筛选：品牌、类别、客户、在保状态、健康度
- 批量操作：导出 Excel、**批量打印二维码**、新增仪器、批量导入
- 列：品牌/型号、序列号、所属客户、站点、在保（含合同号）、健康度、累计维修数、最近服务、**二维码状态**（已贴/未贴）、操作（档案/履历/二维码）

**型号主数据卡**（与知识库联动）：

- 表列：型号、类别、在管数量、巡检项数、PM 项数、案例库数、手册（已上传/缺失）、操作（编辑模板/上传手册）

### 10.6 合同管理

**列表页**：搜索、类型筛选、状态筛选；表列——合同号、客户、类型（色标）、起止、金额、已发生成本（进度条，超 85% 红）、状态。

**详情页（多 Tab）**：

- 基本信息（合同主体、付款条款、签订日期、经办、附件）
- 仪器清单（显示 N/M 总数、巡检频率、PM 频率、配件承担规则）
- SLA 条款（一般/紧急/重大三级）
- 耗材清单（客户自付清单）
- **成本台账**（两列：总览 + 结构，含 AI 预测与风险提示）
- 服务计划（含全年铺排说明）
- 关联任务
- 报告（历史季报/年报）

### 10.7 服务任务

**看板视图**（默认）：5 列 Kanban——待派工 / 已派工 / 进行中 / 待验收 / 已关闭。每卡片包含：

- 任务号、类型标签（4 色区分 维修/巡检/PM/搬迁）
- 客户 + 仪器
- 故障描述（单行省略）
- 工程师、SLA 剩余（≤1h 红字）

**筛选栏**：任务号/客户搜索、类型、工程师、时间；右侧"+ 新建任务"。

**任务详情抽屉**（右侧滑出）：

- 顶部：客户、仪器、问题描述
- **成本明细卡**：工时（按工程师拆分）、配件、差旅、我方总支出、可计费收入、毛利
- **工时轨迹**：出发/到场/开始/离场/返回，每条含 GPS 位置

### 10.8 服务日历

**视图**：月历 7 列，可切换月/周/工程师维度。

**日历单元格**：每个事件两行显示：

- 第 1 行：客户简称 + 类型（色标：巡检蓝 / PM 绿 / 维修红）
- 第 2 行：`👷 工程师名字`（支持单人、多人、外协标记如"王工(外协)"）

**右侧"AI 路线优化"按钮**：弹出调度建议。

**底部 AI 建议卡**：同客户/同片区合并建议、工程师负荷预警、预计节省差旅。

### 10.9 仓库采购

**顶部四卡**：配件 SKU 数 / 耗材 SKU 数 / 低于安全库存数（橙） / 待审批采购（红 + 金额）。

**主体四 Tab**：

#### 10.9.1 采购申请

- 筛选：申请号/申请人、状态、紧急度、平台来源、日期
- 列：申请号、申请人、关联任务、采购原因、紧急度、来源平台标签、金额、状态、申请时间
- **展开行**展示商品明细：
  - 每件商品一卡：图片占位、平台标签（淘宝橙/咸鱼蓝/京东绿）、名称、数量、链接解析出的完整标题、卖家+评分、链接跳转、单价×数量=小计
  - 商品下方展示审批流：申请→后勤审核→老板审批→采购→入库各节点状态+操作人+时间
  - 底部操作按钮：批准/拒绝（待审批时）、开始采购、登记到货、查看详情

#### 10.9.2 配件库存

- 列：SKU、名称、品牌、类别、库存（色标 <安全线红）、安全库存、平均成本、总值、操作（流水/补货）
- 底部 AI 补货建议卡（按消耗速度 + 在管仪器数量）

#### 10.9.3 耗材库存

- 列：SKU、名称、规格、库存、单位、单价

#### 10.9.4 出入库流水

- 列：日期、类型（入库绿/出库蓝/调整橙）、物品、数量、金额、关联单据、成本归属、操作人

### 10.10 报告中心

**两列布局**：

左卡"待生成的季度报告"：

- 说明季度末自动触发机制
- 表列：客户、合同、周期、操作（立即生成）

右卡"AI 报告生成预览"（AI）：

- 实时显示生成中的报告正文
- 操作：编辑 / 导出 PDF / 推送客户

### 10.11 工程师端 App

共 5 个核心屏（原型中以手机框架模拟展示）：

#### 10.11.1 今日任务（首页）

- 顶部：工程师名字 + "今日"
- 三大快捷按钮：扫码 / 接单 / 知识库
- 任务卡列表（按 SLA 紧急度排序）：
  - 类型图标（左彩条）
  - 客户+仪器
  - 故障摘要
  - SLA 剩余（红色告警）

#### 10.11.2 任务执行 + AI 诊断

- 任务顶部：仪器型号、合同内免费标签
- [到场签到 GPS] 按钮
- 故障现象展示
- **AI 诊断助手面板**（紫色 Panel）：TOP3 可能原因 + 置信度 + 建议配件
- 工具行：[语音] [拍照]
- 配件自动带入（勾选项，标"合同承担"）
- [完成并生成报告] 按钮

#### 10.11.3 AI 一键报告

- 勾选已完成项：诊断、配件、照片、签到、工时
- AI 生成进度条
- 报告预览块（客户、仪器、故障、处理、测试）
- [下一步：客户签字]

#### 10.11.4 客户电子签字

- 客户姓名、满意度星级
- **手写签名区**（canvas）
- [清除] / [提交]
- 底部选项：或扫码让客户自己签

#### 10.11.5 采购申请（粘贴电商链接）

- 关联任务（可选下拉）
- 采购原因
- 紧急度（紧急/普通）
- **商品清单区**：
  - 粘贴链接输入框
  - AI 解析卡片（橙色高亮）：商品图、标题、卖家+评分、价格
  - 数量选择器 + 拍图按钮
  - [+ 继续添加商品]（可多平台混用）
- 底部合计
- [提交审批]，底部提示"后勤审核 → 老板审批 → 后勤采购"

### 10.12 客户微信小程序

共 4 个核心屏：

#### 10.12.1 扫码识别

- 绿色顶部条"✓ 已识别仪器"
- 仪器信息卡：品牌型号、SN、所在站点、合同标签（绿色"包年维保"）
- 三大入口：一键报修 / 维护历史 / 联系工程师

#### 10.12.2 一键报修（AI）

- 描述方式三选一：按住说话 / 拍报错画面 / 文字输入
- AI 反问面板（紫色）："最近有没有更换过气瓶？" 带快选按钮
- 期望处理时间单选
- [提交报修]

#### 10.12.3 进度跟踪

- 绿色顶部条"✓ 报修已提交，SLA 4 小时内到场"
- 时间线：已受理 → 已派工 → 工程师出发 → 到场维修 → 维修完成 → 您的签字确认
- 工程师名片：姓名、评分、电话/微信按钮

#### 10.12.4 维修服务确认（签字）

- 维修服务报告预览框（可预览 PDF）
- 满意度星级
- 评价（选填）
- **签字区**（canvas）
- [确认无误并签字]

---

## 十一、技术栈

### 11.1 后端

- Java 21 + Spring Boot 3
- MyBatis-Plus
- Spring Security（JWT + RBAC）
- Redis 7（缓存、会话、队列）
- XXL-Job（定时任务：服务计划生成、季报生成、知识沉淀）
- Hutool 工具集

### 11.2 前端

- 后勤网页：Vue 3 + Vite + Element Plus + Pinia + ECharts
- 工程师/老板 App + H5：uni-app（Vue3 语法）+ uView
- 客户小程序：uni-app 编译小程序端

### 11.3 AI 服务

- Python 3.11 + FastAPI
- vLLM（LLM 推理）
- LangGraph（Agent 编排）
- Milvus
- PaddleOCR / FunASR
- WeasyPrint（PDF）+ matplotlib（图表）

### 11.4 存储与中间件

- MySQL 8
- Redis 7
- Milvus 2.x
- MinIO（文件对象存储，私有化）
- RabbitMQ 或 Redis Stream（异步消息）

### 11.5 运维

- Docker + Docker Compose（单机）或 K3s（小集群）
- Nginx 反代
- Prometheus + Grafana 监控
- Loki 日志

---

## 十二、部署架构

### 12.1 私有化拓扑（单机起步）

```text
             ┌────────────────────────────┐
客户微信 ────▶│ Nginx (TLS)                │
             │   ├─ admin-web (静态)       │
             │   ├─ h5 (工程师/老板)       │
             │   └─ API 反代               │
             └───────┬────────────────────┘
                     │
       ┌─────────────┴──────────────┐
       ▼                            ▼
  ┌─────────┐                 ┌──────────┐
  │ backend │──────────────▶ │ ai-service│
  │ Spring  │                 │ Python   │
  └────┬────┘                 └─────┬────┘
       │                            │
       ├─ MySQL                      ├─ Milvus
       ├─ Redis                      ├─ Qwen (vLLM, GPU)
       ├─ MinIO                      ├─ OCR / ASR
       └─ RabbitMQ                   └─ Embedding
```

### 12.2 硬件规划（一期 MVP）

| 节点 | 配置 | 说明 |
| --- | --- | --- |
| AI 推理服务器 | 2× RTX 4090(24G) 或 1× A100(40G) + 128G RAM | Qwen 32B 量化 + Embedding + OCR |
| 应用服务器 | 16C 32G | backend / admin-web / h5 |
| 数据库服务器 | 8C 32G + SSD | MySQL + Redis + Milvus + MinIO |
| 备份 NAS | 大容量 HDD | 每日全量+增量 |

一期可合并为 2 台：GPU 推理机 + 应用/数据库合并机。

### 12.3 安全合规

- 全私有化部署，不走公网 AI
- TLS 全链路
- 字段级权限 + 操作审计
- 客户数据脱敏后才入向量库
- 每日备份，异地/异机冷备
- 小程序调用统一经后端代理，不直连数据库

---

## 十三、开发计划

### 13.1 一期 MVP（22 周）

| 周 | 模块 | 产出 |
| --- | --- | --- |
| W1-2 | 项目脚手架、CI/CD、私有化部署脚本、GPU 节点准备 | 环境可用 |
| W1-2 | DDL、种子数据 | 数据库 v1 |
| W3-4 | 用户/角色/权限/审计 | 登录打通 |
| W3-5 | 客户/联系人/站点/仪器 + 二维码 | 基础档案 |
| W5-7 | 合同（主档+仪器清单+SLA+耗材+配件条款） | 合同可签订 |
| W6-8 | 服务计划引擎 + 日历 | 计划引擎 |
| W7-10 | 服务任务 + 状态机 + 派工 + 配件使用 + 成本归集（含工时/差旅） | 工单闭环 + 成本台账 |
| W8-9 | AI 基建：vLLM、Milvus、bge、RAG | AI 网关可用 |
| W10-11 | 报修 Agent + 扫码 | 扫码报修自动化 |
| W10-12 | 诊断 Agent | 诊断助手 |
| W11-13 | 工程师 App（任务、拍照、语音、签到、签字） | 移动端上线 |
| W13-14 | 报告 Agent（维修/巡检/PM） | 自动报告 |
| W14-15 | 库存 | 库存闭环 |
| W15-16 | 财务（开票/回款/应收、成本汇总） | 财务模块 |
| W16-17 | 客户小程序（扫码、报修、进度、签字） | C 端上线 |
| W17-18 | 周期报告（季度/年度） + 知识沉淀 Job | 周期报告 |
| W19-20 | 老板看板 + NL2SQL 简版 | 数据可视化 |
| W21 | 压测/安全/UAT | 测试通过 |
| W22 | 数据迁移、培训、灰度、上线 | 正式上线 |

### 13.2 二期（+12 周，上线后增效）

- 智能调度 Agent 完整版
- 合同盈亏智能预警 + 续签
- 搬迁项目全流程
- 应收账款预警
- NL2SQL 完整版
- 工程师语音高级指令

### 13.3 三期（全国布点准备）

- 多区域调度
- 外协结算评价系统
- 预测性维护
- 招投标 AI 助手
- 政府采购/电子发票平台对接

---

## 十四、项目目录结构

```text
RMSV2/
├── backend/                   Spring Boot 后端
│   ├── rms-api/               对外 REST
│   ├── rms-core/              业务核心（合同/任务/计划/成本）
│   ├── rms-ai-gateway/        调 Python AI 服务
│   ├── rms-common/            实体/DTO/工具
│   └── rms-job/               定时任务（服务计划/季报/知识沉淀）
├── ai-service/                Python AI 服务
│   ├── agents/                六个 Agent
│   │   ├── repair_intake.py
│   │   ├── diagnosis.py
│   │   ├── report.py
│   │   ├── dispatch.py
│   │   ├── annual_report.py
│   │   └── nl2sql.py
│   ├── rag/                   RAG 检索与重排
│   ├── models/                模型加载（Qwen/VL/Embedding）
│   ├── utils/                 OCR / ASR / PDF
│   └── api/                   FastAPI
├── admin-web/                 后勤网页 Vue3
├── boss-app/                  老板端 uni-app
├── engineer-app/              工程师端 uni-app
├── customer-mp/               客户微信小程序（uni-app 小程序端）
├── deploy/                    docker-compose / K8s YAML
├── docs/                      设计文档
│   ├── RMSV2-开发文档.md        本文件
│   ├── 线框图.md                （后续补充）
│   └── API 规范.md              （后续补充）
└── README.md
```

---

## 十五、附录

### 15.1 术语表

| 术语 | 含义 |
| --- | --- |
| AMC | Annual Maintenance Contract，包年维保 |
| PM | Preventive Maintenance，预防性维护 |
| SLA | Service Level Agreement，服务等级协议（响应/到场/修复时效） |
| RAG | Retrieval-Augmented Generation，检索增强生成 |
| 合同内 / is_free | 任务是否合同覆盖、对客户免费 |
| cost_owner | 配件成本归属：我方承担 CONTRACT / 客户自付 CUSTOMER |
| 周期报告 | 月/季/半年/年度汇总报告 |

### 15.2 关键决策记录

| 日期 | 决策 |
| --- | --- |
| 2026-04-16 | 系统主轴为"合同 + 服务计划"，非单纯工单 |
| 2026-04-16 | 全私有化部署，AI 全本地 |
| 2026-04-16 | 三大业务线：包年维保 / 维修 / 搬迁 |
| 2026-04-16 | 政府客户为主，数据安全与合规优先 |
| 2026-04-17 | 内部仅 3 角色：老板 / 工程师 / 后勤 |
| 2026-04-17 | 客户微信小程序；工程师/老板 App+网页；后勤仅网页 |
| 2026-04-17 | 成本管理为系统重点，支持多工程师协作工时、差旅、配件归集 |
| 2026-04-17 | 保内任务自动入季度维保报告 |
| 2026-04-17 | 维修记录自动沉淀为诊断助手知识库案例 |
| 2026-04-17 | 客户视角拆为三个并列入口：客户管理 / 维保客户 / 仪器管理 |
| 2026-04-17 | 仪器管理作为全局数据库，与型号主数据 + 知识库联动 |
| 2026-04-17 | 采购申请支持粘贴淘宝/咸鱼/京东链接，AI 自动解析商品信息，流程为工程师起单 → 后勤审核 → 老板审批 → 后勤采购 → 入库 |
| 2026-04-17 | 维保客户详情页增加完整成本视图：成本总览 / 成本结构 / 月度趋势 / 按仪器分摊 / 工程师工时 |
| 2026-04-17 | 服务日历日历单元格显示执行工程师（支持多人协作与外协标识） |
| 2026-04-17 | Web 管理台菜单按 4 组（客户与资产/业务执行/报告/移动端预览）重新组织 |

### 15.3 待定事项（需继续确认）

- 团队规模与开发资源
- 具体硬件采购时间
- 小程序主体资质准备情况
- 现有数据（Excel/旧系统）迁移范围
- 招投标文档模板沉淀（二期）
- 与财务软件（金蝶/用友）对接需求

---

## 文档结束
