# 08 · 成本管理（系统重点）

## 1. 概述

**目标**：**每一个任务都能追溯到工程师 × 工时 × 费用**；以此支撑合同盈亏分析、续签决策、工程师绩效、经营决策。

**核心原则**：

1. 所有成本数据从业务事件自动归集，避免二次录入
2. 成本与收入分开记录，毛利自动算
3. 配件/耗材必须标"合同承担 vs 客户自付"
4. 工时事件 GPS 校验，防止虚报

## 2. 数据模型

### 2.1 `task_timesheet` 工时事件流水

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| task_id | BI FK | 是 | |
| engineer_id | BI FK | 是 | |
| event_type | S(20) | 是 | 见下表 |
| event_time | DT | 是 | |
| lng, lat | DEC(10,6) | 否 | GPS 必须（手动补录除外） |
| accuracy_meters | I | 否 | GPS 精度 |
| photo_url | S(500) | 否 | 到场/离场强烈建议自拍佐证 |
| source | S(20) | 是 | `APP`/`MANUAL` |
| note | S(200) | 否 | source=MANUAL 时必填原因 |
| created_at | DT | 是 | |

**事件类型**：

| event_type | 含义 | 约束 |
| --- | --- | --- |
| DEPART | 从出发地动身 | 必须在 ARRIVE 之前 |
| ARRIVE | 到达现场 | 必须有 GPS，校验距离 site<500m 或附 note |
| START_WORK | 开始实质工作 | 通常紧随 ARRIVE 几分钟 |
| PAUSE | 暂停（等件、接电话） | 可选 |
| RESUME | 继续 | 必须有未闭合的 PAUSE |
| LEAVE | 离开现场 | 必须晚于 ARRIVE |
| RETURN | 返回出发地（用于统计在途） | 可选 |

### 2.2 工时计算规则

基于事件序列：

```text
在途时长 = max(0, ARRIVE - DEPART) + max(0, RETURN - LEAVE)
现场时长 = LEAVE - ARRIVE
实际工作时长 = Σ(连续 START_WORK/RESUME 到下一个 PAUSE/LEAVE)

工时成本 = 实际工作时长(小时) × engineer_rate(按 event_time 取当期单价)

差旅时间是否计费：按系统参数 `TRAVEL_TIME_CHARGEABLE` 决定（默认否）
等待时间是否计费：PAUSE-RESUME 段默认不计入工作时长
```

### 2.3 `task_expense` 差旅杂费

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| task_id | BI FK | 是 | |
| engineer_id | BI FK | 否 | 哪位工程师发生 |
| expense_type | S(20) | 是 | `TRANSPORT`（公共交通）/`FUEL`（油费）/`TOLL`（高速）/`PARKING`/`MEAL`/`LODGING`/`OTHER` |
| amount | DEC(10,2) | 是 | 金额 |
| occurred_on | D | 是 | |
| invoice_url | S(500) | 否 | 发票/小票扫描 |
| ocr_parsed | JSON | 否 | AI OCR 解析结果 |
| approval_status | S(20) | 是 | `PENDING`/`APPROVED`/`REJECTED` |
| approver_id | BI | 否 | |
| approved_at | DT | 否 | |
| reject_reason | S(200) | 否 | |
| remark | S(300) | 否 | |
| created_at | DT | 是 | |

**审批规则**（在系统参数中可调）：

- 单笔 ≤ ¥50 → 自动批准
- 单笔 ≤ ¥200 → STAFF 审批
- > ¥200 → BOSS 审批
- MEAL/LODGING 无论金额必 BOSS 审

### 2.4 `task_cost_summary` 成本汇总快照

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| task_id | PK BI | |
| labor_cost | DEC(14,2) | 自有工程师工时成本 |
| outsource_cost | DEC(14,2) | 外协工程师工时/结算 |
| parts_cost_bear | DEC(14,2) | 我方承担配件成本 |
| parts_cost_billable | DEC(14,2) | 向客户计费的配件 |
| consumable_cost_bear | DEC(14,2) | |
| consumable_cost_billable | DEC(14,2) | |
| expense_cost | DEC(14,2) | 差旅（通常我方承担） |
| other_cost | DEC(14,2) | 其他杂项 |
| total_cost | DEC(14,2) | 我方总支出（各 _cost 之和，不含 billable） |
| revenue | DEC(14,2) | 可计费收入（报价金额 + 耗材自付 + 配件客户自付） |
| gross_profit | DEC(14,2) | revenue - total_cost |
| total_hours | DEC(10,2) | 工时合计 |
| engineer_count | I | 参与工程师数 |
| updated_at | DT | |
| computed_version | I | 乐观锁防并发覆盖 |

### 2.5 `engineer_rate` 见 `07-engineer-dispatch.md`

## 3. 业务规则

### 3.1 成本归集触发器

任何以下事件发生 → 异步重算 `task_cost_summary`：

- task_timesheet 新增/修改
- task_parts_usage 新增/修改/删除
- task_consumable_usage 新增/修改/删除
- task_expense 审批通过或拒绝
- engineer_rate 变更（影响已发生工时成本重算）

实现：消息队列（RabbitMQ 或 Redis Stream）异步处理 `cost.recompute.{taskId}` 事件；5 秒内无新事件则执行，避免频繁重算。

### 3.2 cost_owner 判断规则（配件）

```pseudo
function determineCostOwner(task, parts_id, amount):
    if task.contract_id is null:
        return CUSTOMER  // 非合同任务

    contract = loadContract(task.contract_id)
    ci = getContractInstrument(contract.id, task.instrument_id)

    switch ci.parts_policy:
        case NONE: return CUSTOMER
        case FULL: return CONTRACT
        case EXCLUDE_LIST:
            if parts_id in ci.parts_exclude_list: return CUSTOMER
            else return CONTRACT
        case LIMIT_AMOUNT:
            used_in_year = sum(
                parts_cost_bear WHERE contract_id=contract.id AND year=current)
            if used_in_year + amount <= ci.parts_limit_amount:
                return CONTRACT
            else:
                return CUSTOMER  // 或部分 CONTRACT 部分 CUSTOMER（一期简单处理：全部 CUSTOMER）
```

### 3.3 cost_owner 判断规则（耗材）

如果耗材在 contract_consumable 清单里，`cost_owner=CUSTOMER`，单价取 contract_consumable.unit_price；否则按 contract 配件规则（通常合同没写的耗材归我方）。

### 3.4 工时异常检测

- 同一工程师同时在两个任务有重叠 timesheet → 异常，告警人工复核
- ARRIVE 无 GPS 或距离 site > 1km → 标记"位置可疑"
- 工作时长 > 12 小时 → 告警
- 无 LEAVE 持续 > 24h → 系统自动 LEAVE + 告警

### 3.5 差旅 OCR

工程师上传发票 → AI OCR 解析：

- 金额
- 时间
- 类型（从"过路费"、"餐饮"等关键词推断）
- 车牌号/餐厅名

自动填入表单，工程师确认。

### 3.6 合同级聚合

合同成本台账 = sum(task_cost_summary) WHERE contract_id 聚合，内存里进一步按月/按仪器/按工程师分组输出各视图。

Redis 缓存策略：

- key: `contract:cost:{id}:total`（总视图）
- key: `contract:cost:{id}:by-instrument`
- key: `contract:cost:{id}:by-engineer`
- key: `contract:cost:{id}:monthly-trend`
- TTL: 10 min
- 任何 task_cost_summary 更新时 DEL 这些 key

## 4. API 契约

### 4.1 工时

- `GET /api/tasks/{id}/timesheet` 事件列表
- `POST /api/tasks/{id}/timesheet` 单条事件（工程师 App 打点）
- `POST /api/tasks/{id}/timesheet/manual` 手动补录（含 note）
- `PUT /api/timesheets/{id}` 修正 GPS/时间（仅 STAFF/BOSS，审计）
- `GET /api/tasks/{id}/worked-hours` 计算好的工时（前端减负）

### 4.2 差旅

- `POST /api/tasks/{id}/expense` 创建
- `POST /api/expenses/{id}/ocr` multipart 上传发票 → 返回解析建议
- `GET /api/expenses?approvalStatus=&engineerId=&from=&to=&page=`
- `POST /api/expenses/{id}/approve`
- `POST /api/expenses/{id}/reject` Body `{ reason }`

### 4.3 成本查询

- `GET /api/tasks/{id}/cost` task_cost_summary
- `GET /api/contracts/{id}/cost-ledger` 全视图
- `GET /api/contracts/{id}/cost-ledger/by-instrument`
- `GET /api/contracts/{id}/cost-ledger/by-engineer`
- `GET /api/contracts/{id}/cost-ledger/monthly`
- `POST /api/tasks/{id}/cost/recompute` 手动触发重算

## 5. 前端交互

### 5.1 任务详情成本抽屉

主文档 §10.7。

### 5.2 合同/维保客户详情成本台账

主文档 §10.3.2 / §10.6 成本台账 Tab。

### 5.3 工程师 App 差旅报销

- 新建 → 拍发票 → OCR 填单 → 提交
- 我的报销历史、待审批

## 6. 边界与异常

1. **GPS 作弊**：APP 层必须使用系统 GPS，不接受用户输入；后端对距离异常自动复核
2. **断网打点**：离线缓存，同步后按 event_time 补录，source=APP，但附 `offline_synced_at`
3. **单价回溯**：engineer_rate 修改了历史区间影响 timesheet 的计算 → 强制 BOSS 二次确认 + 发重算事件
4. **任务合并**：多任务合并为一次上门的场景，工时需按任务拆分（一期让工程师手动指定比例）
5. **成本负值**：理论上可能（如退配件），不禁止但告警

## 7. AI 集成点

### 7.1 发票 OCR

PaddleOCR + LLM 后处理识别字段。输入图片，输出结构化 JSON。

### 7.2 成本预警

合同级聚合后：

- 已发生成本占比 > 时间进度 + 20pp → 红色预警
- 趋势线性外推预测年末总成本

### 7.3 工时异常识别

LLM 辅助判断：看 timesheet 序列 + GPS 是否合理（如"到场"在另一个城市）。

## 8. 测试要点

- 工时计算边界（无 DEPART、无 LEAVE、连续 PAUSE）
- 单价跨期变更
- 并发重算（两个 task 同时完成配件登记）
- OCR 识别失败降级
- 合同配件承担规则各种 policy 分支
- Redis 缓存失效时序

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
