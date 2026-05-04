# 06 · 服务任务

## 1. 概述

**目标**：服务任务是系统核心事务实体，所有现场工作、成本归集、报告生成都围绕它。

**任务类型**：

- `REPAIR` 维修（含保内免费和保外收费）
- `INSPECTION` 巡检
- `PM` 预防性维护
- `RELOCATION` 搬迁（项目制，可能有多个子任务）
- `CONSUMABLE` 耗材更换（可独立或附随其他任务）

**来源**：

- `CUSTOMER` 客户主动（电话、微信）
- `QR` 扫码自助报修
- `PLAN` 服务计划自动生成
- `PROACTIVE` 工程师现场发现

## 2. 数据模型

### 2.1 `service_task` 任务主表

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| task_no | S(30) UK | 是 | 格式 `T-{yyMM}-{serial4}` |
| task_type | S(20) | 是 | 枚举见上 |
| source | S(20) | 是 | 枚举见上 |
| source_ref | S(100) | 否 | 来源引用，如 service_plan.id、miniapp openid、phone |
| contract_id | BI FK | 否 | 关联合同（AMC 内任务必有） |
| customer_id | BI FK | 是 | |
| site_id | BI FK | 否 | |
| instrument_id | BI FK | 否 | 可选（某些搬迁涉及多台，用子任务表） |
| fault_desc | T | 是 | 故障/服务请求描述 |
| priority | S(20) | 是 | `NORMAL`/`URGENT`/`CRITICAL`，默认 NORMAL |
| sla_response_deadline | DT | 否 | 响应截止 |
| sla_arrive_deadline | DT | 否 | 到场截止 |
| sla_fix_deadline | DT | 否 | 修复截止 |
| expected_arrive_at | DT | 否 | 约定到场时间 |
| status | S(20) | 是 | 见 §3 状态机 |
| primary_engineer_id | BI FK | 否 | 主修工程师（派工后填） |
| is_free | TI | 是 | 是否合同内免费，默认按合同判断 |
| quotation_id | BI FK | 否 | 报价单 ID（收费任务有）|
| quotation_status | S(20) | 否 | `DRAFT`/`SENT`/`APPROVED`/`REJECTED` |
| quotation_approved_at | DT | 否 | 客户确认时间 |
| responded_at | DT | 否 | 首次响应时间 |
| arrived_at | DT | 否 | 到场时间（由 timesheet 触发填） |
| fixed_at | DT | 否 | 修复完成 |
| verified_at | DT | 否 | 客户签字验收 |
| closed_at | DT | 否 | 关闭时间 |
| cancelled_at | DT | 否 | |
| cancelled_reason | S(200) | 否 | |
| total_cost | DEC(14,2) | 是 | 从 task_cost_summary 冗余 |
| revenue | DEC(14,2) | 是 | 同上 |
| rating | I | 否 | 客户评分 1-5 |
| remark | T | 否 | |
| created_by | BI | 是 | |
| created_at | DT | 是 | |
| updated_at | DT | 是 | |

**索引**：`uk_task_no`、`idx_status`、`idx_contract`、`idx_customer`、`idx_instrument`、`idx_engineer (primary_engineer_id, status)`、`idx_sla (sla_fix_deadline, status)` 便于超时扫描。

### 2.2 `task_engineer` 任务-工程师多对多

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| task_id | BI FK | |
| engineer_id | BI FK | |
| role | S(20) | `LEAD`/`ASSIST`/`HANDOVER` |
| joined_at | DT | |
| left_at | DT | |
| remark | S(200) | |

**唯一约束**：`uk_task_eng (task_id, engineer_id)`（同一工程师只在同一任务出现一次，角色升级更新原行）。

### 2.3 `task_diagnosis` 诊断记录

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| task_id | BI FK UK | 1:1 |
| symptom | T | 经工程师整理的现象描述 |
| ai_suggestion | JSON | `{ topCauses: [{cause, confidence, parts}], referenceCases: [taskIds] }` |
| ai_used | TI | 是否采用 AI 建议 |
| final_cause | T | 最终判定原因 |
| solution | T | 处理方案 |
| recurrence_risk | S(20) | `LOW`/`MEDIUM`/`HIGH` |
| diagnosed_by | BI | |
| diagnosed_at | DT | |

### 2.4 `task_parts_usage` 配件使用

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| task_id | BI FK | 是 | |
| parts_id | BI FK | 否 | 可为空（临时从外部采购未入库） |
| parts_name | S(200) | 是 | 冗余便于历史查询 |
| parts_sku | S(50) | 否 | |
| qty | DEC(10,2) | 是 | |
| unit | S(20) | 否 | |
| unit_cost | DEC(10,2) | 是 | 成本 |
| unit_price_to_customer | DEC(10,2) | 否 | 客户自付单价（cost_owner=CUSTOMER 时用） |
| cost_owner | S(20) | 是 | `CONTRACT`/`CUSTOMER` |
| inventory_flow_id | BI | 否 | 关联出库流水 |
| remark | S(200) | 否 | |
| used_at | DT | 是 | |

### 2.5 `task_consumable_usage` 耗材使用

与 parts_usage 结构类似，但按 `contract_consumable` 匹配单价。

### 2.6 `task_timesheet` 工时事件流水

见 `08-cost-management.md` §2.2 详述。关键字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| task_id | BI FK | |
| engineer_id | BI FK | |
| event_type | S(20) | `DEPART`/`ARRIVE`/`START_WORK`/`PAUSE`/`RESUME`/`LEAVE`/`RETURN` |
| event_time | DT | |
| lng, lat | DEC(10,6) | GPS 坐标 |
| photo_url | S(500) | 可选佐证照片 |
| source | S(20) | `APP`/`MANUAL` |
| note | S(200) | 特别是手动补录时说明原因 |

### 2.7 `task_expense` 差旅杂费

见 `08-cost-management.md` §2.3。

### 2.8 `task_worklog` 现场记录

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| task_id | BI FK | |
| log_type | S(20) | `PHOTO`/`VIDEO`/`VOICE`/`TEXT`/`CHECKIN` |
| content | T | 文字或语音转写 |
| file_url | S(500) | 媒体文件 URL |
| file_size | BI | |
| duration | I | 视频/语音秒数 |
| lng, lat | DEC(10,6) | |
| created_by | BI | 通常是 engineer |
| created_at | DT | |

### 2.9 `task_acceptance` 验收

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| task_id | BI FK UK | |
| customer_signer_name | S(50) | 签字人姓名 |
| customer_signer_phone | S(20) | |
| signature_url | S(500) | 手写签名图 |
| signature_mode | S(20) | `ONSITE`（工程师 App 上签）/`REMOTE`（小程序远程签）|
| signed_at | DT | |
| rating | I | 1-5 |
| comment | T | |
| report_url | S(500) | 生成的服务报告 PDF |
| report_generated_at | DT | |

### 2.10 `task_quotation` 报价单

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| task_id | BI FK | |
| quote_no | S(30) UK | `Q-{yyMM}-{serial}` |
| items | JSON | `[{name, qty, unit, unitPrice, amount, note}]` |
| labor_amount | DEC(14,2) | |
| parts_amount | DEC(14,2) | |
| expense_amount | DEC(14,2) | |
| tax_rate | DEC(5,2) | |
| total_amount | DEC(14,2) | |
| valid_days | I | 报价有效期 |
| status | S(20) | `DRAFT`/`APPROVED_INTERNAL`/`SENT`/`CUSTOMER_APPROVED`/`REJECTED`/`EXPIRED` |
| internal_approved_by | BI | 老板内部批 |
| customer_confirmed_by | S(50) | 客户方确认人 |
| customer_confirmed_at | DT | |
| file_url | S(500) | 报价单 PDF |
| created_by | BI | |
| created_at | DT | |

### 2.11 `task_cost_summary` 成本快照

见 `08-cost-management.md`。

## 3. 状态机

```text
┌─────────────────────────────────────────────────────────────┐
│  NEW（新建）                                                 │
│    ├─[派工]────────→ DISPATCHED                             │
│    └─[取消]────────→ CANCELLED                              │
│                                                             │
│  DISPATCHED（已派工）                                        │
│    ├─[出发打卡]────→ EN_ROUTE                               │
│    ├─[改派]────────→ DISPATCHED（换人）                     │
│    └─[取消]────────→ CANCELLED                              │
│                                                             │
│  EN_ROUTE（在途）                                            │
│    └─[到场打卡]────→ ONSITE                                 │
│                                                             │
│  ONSITE（到场）                                              │
│    ├─[诊断完成]────→ DIAGNOSED                              │
│    └─[放弃]────────→ CANCELLED                              │
│                                                             │
│  DIAGNOSED（已诊断）                                         │
│    ├─[合同内/小额]→ REPAIRING                               │
│    └─[需报价]──────→ QUOTING                                │
│                                                             │
│  QUOTING（报价中）                                           │
│    ├─[客户确认]────→ REPAIRING                              │
│    ├─[客户拒绝]────→ CLOSED（未成交，仅产生差旅成本）        │
│    └─[报价超时]────→ CLOSED                                 │
│                                                             │
│  REPAIRING（维修中）                                         │
│    ├─[完工]────────→ DONE                                   │
│    └─[转场]────────→ ONSITE（多次往返场景）                 │
│                                                             │
│  DONE（完工）                                                │
│    ├─[客户签字]────→ VERIFIED                               │
│    └─[退回]────────→ REPAIRING（客户验收不通过）            │
│                                                             │
│  VERIFIED（已验收）                                          │
│    └─[关闭]────────→ CLOSED                                 │
│                                                             │
│  CLOSED / CANCELLED → 终态                                  │
└─────────────────────────────────────────────────────────────┘
```

**关键规则**：

- 状态只能前进，不能跳跃（REPAIRING 不能直接跳到 CLOSED，必须经 DONE→VERIFIED）
- ENGINEER 角色只能推进 ONSITE→DIAGNOSED→REPAIRING→DONE；其他状态由 STAFF 或 BOSS 操作
- 客户签字触发 DONE→VERIFIED；无客户签字情况下 STAFF 可代签但需批注 `signature_mode=STAFF_REPRESENT`
- 巡检/PM 类型跳过 DIAGNOSED/QUOTING：ONSITE→REPAIRING 改为 ONSITE→EXECUTING（直接执行检查项）

## 4. 业务规则

### 4.1 任务创建

不同 source 入口：

**扫码报修（CUSTOMER + QR）**：

1. 小程序扫码携带 instrumentQr
2. 后端查询仪器、客户、当前 ACTIVE AMC 合同
3. 创建 task: is_free=(合同存在 且 配件政策允许)
4. 根据合同 SLA 计算 `sla_*_deadline`
5. 推送后勤

**后勤录入（CUSTOMER 非扫码）**：同上流程但无 instrumentQr，需选仪器。

**服务计划生成（PLAN）**：计划转任务时自动创建，task_type=INSPECTION/PM。

**工程师自建（PROACTIVE）**：多发生于巡检现场发现异常，新建 REPAIR 子任务关联当前任务。

### 4.2 派工

手动派工：STAFF 在任务列表选中任务 → 选工程师 → 确认。
智能派工：调用调度 Agent 推荐，接受即派。

派工成功后：

- `primary_engineer_id` 设定
- `task_engineer` 插入一行 role=LEAD
- 推送 App 通知工程师
- 状态 DISPATCHED

### 4.3 改派

- STAFF 可随时改派，新老工程师各一条 task_engineer，原 lead 自动 left_at=now
- 工时/差旅不自动清空
- 审计日志记录

### 4.4 多工程师协作

- `POST /api/tasks/{id}/add-engineer` 增加协作
- 到场签到每人独立
- 工时按人独立计算
- 报告署名 = 所有参与工程师

### 4.5 合同内免费判断

```pseudo
is_free =
  task_type in (INSPECTION, PM) OR
  (contract_id != NULL AND contract.status=ACTIVE AND
   task.instrument_id in contract_instrument AND
   parts_policy allows)
```

触发时机：任务创建时初值 + 合同变更时刷新未关闭任务。

### 4.6 SLA 超时处理

每 10 分钟批处理扫描：

```text
for each task where status not in (VERIFIED, CLOSED, CANCELLED):
    if now > sla_response_deadline and responded_at is null:
        raise alert RESPONSE_OVERDUE
    if now > sla_arrive_deadline and arrived_at is null:
        raise alert ARRIVE_OVERDUE
    if now > sla_fix_deadline and fixed_at is null:
        raise alert FIX_OVERDUE
```

Alert 推送后勤、主修工程师、老板。影响季度报告的"SLA 达成率"。

### 4.7 报价流

非合同内或合同外项目必须报价：

1. 工程师诊断完输入建议配件和工时 → 报价草稿
2. STAFF 校对金额 → 提交内部审批
3. BOSS 审批（超阈值 ¥X 必审；小额可免）
4. 发送客户（微信/小程序/邮件）
5. 客户确认（小程序签字或电话口头 → STAFF 代录）
6. → REPAIRING

### 4.8 关闭条件

- status = VERIFIED
- 所有 parts_usage 已登记并与 inventory 同步
- 所有 timesheet 完整（至少有 ARRIVE 和 LEAVE）
- 验收单已签字
- 报告已生成

关闭后：

- 刷新 instrument.last_service_at / total_repairs 等
- 触发知识库案例沉淀（见 §7）
- 触发合同成本台账缓存失效

## 5. API 契约

### 5.1 任务 CRUD

- `GET /api/tasks?status=&type=&engineerId=&customerId=&from=&to=&page=`
- `GET /api/tasks/{id}` 完整详情
- `POST /api/tasks` 创建
- `PUT /api/tasks/{id}` 基本信息修改（仅 NEW/DISPATCHED 允许改 fault_desc/priority/expected_arrive）
- `POST /api/tasks/{id}/cancel` Body `{ reason }`

### 5.2 任务看板

- `GET /api/tasks/kanban` 按 status 分组返回列

### 5.3 派工

- `POST /api/tasks/{id}/dispatch` Body `{ engineerId, reason? }`
- `POST /api/tasks/{id}/reassign` Body `{ engineerId, reason }`
- `POST /api/tasks/{id}/add-engineer` Body `{ engineerId, role }`
- `POST /api/tasks/{id}/remove-engineer` Body `{ engineerId }`

### 5.4 现场操作（工程师 App）

- `POST /api/tasks/{id}/checkin` Body `{ eventType, lng, lat, photoUrl? }` 记录 timesheet
- `POST /api/tasks/{id}/diagnosis` Body `{ symptom, finalCause, solution, aiUsed }`
- `POST /api/tasks/{id}/parts` Body `{ items: [...] }` 登记配件使用
- `POST /api/tasks/{id}/consumables` Body `{ items: [...] }`
- `POST /api/tasks/{id}/worklog` Body `{ logType, content, fileUrl }` 或 multipart
- `POST /api/tasks/{id}/voice-transcribe` multipart 音频 → 返回文字 → 追加到 worklog

### 5.5 报价

- `POST /api/tasks/{id}/quotation` 创建/更新
- `POST /api/quotations/{id}/submit`
- `POST /api/quotations/{id}/approve` (BOSS)
- `POST /api/quotations/{id}/send-to-customer`
- `POST /api/quotations/{id}/customer-approve` 客户小程序
- `GET /api/quotations/{id}/pdf`

### 5.6 完工/验收/关闭

- `POST /api/tasks/{id}/done` 工程师点完工，触发报告生成
- `POST /api/tasks/{id}/generate-report` 触发 Report Agent
- `GET /api/tasks/{id}/report` 下载 PDF
- `POST /api/tasks/{id}/acceptance` Body `{ signerName, signerPhone, signatureUrl, rating, comment, mode }`
- `POST /api/tasks/{id}/close`
- `POST /api/tasks/{id}/remote-sign-request` 发送客户远程签字链接

### 5.7 AI

- `POST /api/tasks/{id}/ai-diagnose` 调诊断 Agent
- `POST /api/tasks/intake/parse` Body `{ text, audioUrl?, imageUrl? }` 自然语言报修解析

## 6. 前端交互

### 6.1 Web 看板

详见主文档 §10.7。

### 6.2 工程师 App

详见主文档 §10.11。

## 7. 边界与异常

1. **并发签到**：同任务不同工程师独立事件流，互不影响
2. **GPS 异常**：允许工程师手动补签到，source=MANUAL + 必填 note
3. **离线作业**：App 本地缓存 timesheet 事件，恢复网络后补传；后端按 event_time 排序而非上传时间
4. **报告失败**：自动重试 3 次，失败推送人工介入
5. **客户失联无法签字**：STAFF 代签（需 BOSS 审批），保留待补签流程
6. **SLA 时钟暂停**：客户原因导致延误（如拒访）允许 STAFF 手动暂停 SLA 倒计时，写审计日志

## 8. AI 集成点

### 8.1 自然语言报修解析 Agent

输入：text/语音/图片；输出：结构化字段

### 8.2 诊断 Agent（RAG）

见 `14-ai-agents.md`

### 8.3 报告 Agent

见 `12-report.md`

### 8.4 知识库沉淀

任务 CLOSED 触发：

- 提取诊断字段 + 配件 + 工时 + 现象 + 照片
- 客户信息脱敏（仅保留行业/区域）
- 写 `knowledge_doc(doc_type=CASE, source_task_id=task.id)` 
- 向量化索引

入库条件：

- status=CLOSED 且 verified_at 有效
- rating >= 3
- 同型号同故障码最新 1 条保留

## 9. 测试要点

- 完整状态流转单元测试
- 多工程师协作
- SLA 自动计算
- 合同内免费判断各种 policy
- GPS 事件乱序到达
- 报价金额审批分支
- 取消/作废的数据清理

## 10. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
