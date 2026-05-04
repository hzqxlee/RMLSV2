# 04 · 合同管理

## 1. 概述

**目标**：支持三类合同（AMC / 维修 / 搬迁）的参数化管理，合同是"成本归集 + 服务计划 + 报告周期"的核心轴心。

**关键点**：

- 一份合同覆盖多台仪器（仪器清单）
- 巡检/PM 频率、SLA、耗材、配件承担**全部按合同配置**
- 合同激活立即触发服务计划自动铺排
- 实时成本台账 + AI 盈亏预测

## 2. 数据模型

### 2.1 `contract` 合同主档

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| contract_no | S(50) UK | 是 | 合同编号，格式 `HT{yyMM}-{serial}`，如 `HT2604-0012` |
| customer_id | BI FK | 是 | |
| contract_type | S(20) | 是 | 枚举：`AMC`/`REPAIR`/`RELOCATION` |
| start_date | D | 是 | |
| end_date | D | 是 | AMC 必填，通常一年；REPAIR/RELOCATION 可以是单次范围 |
| amount | DEC(14,2) | 是 | 合同总金额 |
| payment_terms | S(200) | 否 | 付款条款文本 |
| payment_schedule | JSON | 否 | 结构化付款计划：`[{stage:"首付", pct:30, days:0}, ...]` |
| status | S(20) | 是 | 枚举：`DRAFT`/`PENDING_APPROVAL`/`ACTIVE`/`EXPIRED`/`TERMINATED`/`CANCELLED` |
| report_cycle | S(20) | 是 | 周期报告：`NONE`/`MONTHLY`/`QUARTERLY`/`SEMI_ANNUAL`/`ANNUAL`，AMC 默认 QUARTERLY |
| signed_date | D | 否 | 签订日期 |
| signed_file_url | S(500) | 否 | 合同扫描件 |
| tender_file_url | S(500) | 否 | 中标通知书 |
| tech_response_file_url | S(500) | 否 | 技术响应文件 |
| salesperson_id | BI | 否 | 内部销售/老板 |
| created_by | BI | 是 | |
| approved_by | BI | 否 | 老板审批 |
| approved_at | DT | 否 | |
| terminated_reason | T | 否 | |
| remark | T | 否 | |
| created_at | DT | 是 | |
| updated_at | DT | 是 | |

**索引**：`uk_contract_no`、`idx_customer`、`idx_type_status (contract_type, status)`、`idx_dates (start_date, end_date)`。

### 2.2 `contract_instrument` 合同仪器清单

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| contract_id | BI FK | 是 | |
| instrument_id | BI FK | 是 | |
| inspection_freq | I | 否 | 本合同内该仪器巡检频次/年，AMC 必填 |
| pm_freq | I | 否 | PM 频次/年，AMC 必填（通常 1） |
| parts_policy | S(20) | 是 | 枚举：`FULL`（全部承担）/`LIMIT_AMOUNT`（限额承担）/`EXCLUDE_LIST`（排除清单）/`NONE`（不承担，即维修另收费） |
| parts_limit_amount | DEC(14,2) | 否 | parts_policy=LIMIT_AMOUNT 时的年度限额 |
| parts_exclude_list | JSON | 否 | parts_policy=EXCLUDE_LIST 时的排除 SKU/品类数组 |
| included_pm_items | JSON | 否 | 本合同包含的 PM 项 ID 数组（覆盖型号默认） |
| included_inspection_items | JSON | 否 | 同上 |
| remark | T | 否 | |

**唯一约束**：`uk_contract_inst (contract_id, instrument_id)`
**索引**：`idx_instrument`。

### 2.3 `contract_sla` SLA 条款

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| contract_id | BI FK | 是 | |
| priority | S(20) | 是 | `NORMAL`/`URGENT`/`CRITICAL` |
| response_hours | I | 是 | 响应时效（小时） |
| arrive_hours | I | 是 | 到场时效 |
| fix_hours | I | 是 | 修复时效 |
| penalty_rule | S(200) | 否 | 超时违约条款文本 |

一份合同通常有 1-3 条（按优先级分）。

### 2.4 `contract_consumable` 耗材清单（客户自付）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| contract_id | BI FK | 是 | |
| name | S(100) | 是 | |
| spec | S(100) | 否 | |
| unit | S(20) | 是 | |
| unit_price | DEC(10,2) | 是 | 客户自付单价 |
| yearly_quota | I | 否 | 年度额度（超出按标价） |
| remark | T | 否 | |

### 2.5 `contract_change_log` 合同变更日志

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| contract_id | BI FK | |
| change_type | S(20) | `AMEND`/`EXTEND`/`TERMINATE`/`ADD_INST`/`REMOVE_INST` |
| before_val | JSON | |
| after_val | JSON | |
| changed_by | BI | |
| changed_at | DT | |
| remark | T | |

## 3. 状态机

```text
DRAFT (起草)
  ├─[提交审批]──→ PENDING_APPROVAL
  └─[取消]─────→ CANCELLED

PENDING_APPROVAL
  ├─[老板批准]─→ ACTIVE   ※ 触发服务计划生成
  └─[老板拒绝]─→ DRAFT

ACTIVE
  ├─[自然到期]─→ EXPIRED
  ├─[提前终止]─→ TERMINATED（需填 terminated_reason）
  └─[变更]────→ ACTIVE（写 change_log）

EXPIRED / TERMINATED / CANCELLED → 终态，不可返回
```

## 4. 业务规则

### 4.1 合同编号规则

格式：`HT{yyMM}-{serial4}`

- yy = 起始年份后两位
- MM = 起始月份
- serial4 = 该月内 4 位自增（跨合同类型共享序号）

示例：`HT2604-0012` = 2026 年 4 月第 12 份合同。

**生成时机**：创建 DRAFT 即生成，永不复用。

### 4.2 起草到激活

1. 起草：必填字段校验（name、customer、type、dates、amount）
2. AMC 类型额外校验：
   - 至少 1 台仪器
   - 每台仪器必须设 `inspection_freq` 和 `pm_freq`
   - 至少 1 条 SLA
   - `parts_policy` 必选
3. 提交审批后**不允许修改**，仅老板可批准/拒绝
4. 批准即 ACTIVE，触发：
   - 服务计划引擎生成全年巡检/PM
   - 仪器 `warranty_status` 刷新
   - `customer.total_contract_amount` 刷新

### 4.3 合同变更

ACTIVE 状态允许变更，每次变更写 change_log：

- 追加仪器：合同当年剩余时长按比例增加计划
- 移除仪器：未执行的服务计划取消
- 延长到期：对应追加服务计划
- 金额调整：刷新成本台账

### 4.4 终止

- 需老板操作
- 终止日期 <= 今日
- 所有未来的服务计划 status=CANCELLED
- 所有进行中任务保留但停止新建

### 4.5 到期续签

- 到期前 60 天自动提醒后勤、老板
- AI 生成续签谈判建议（基于本合同利润率、建议涨幅）
- 续签新建独立合同，原合同到期后 EXPIRED

### 4.6 成本台账（关键衍生逻辑）

不单独建表，而是从 `task_cost_summary` 聚合。视图：

```sql
SELECT
  c.id AS contract_id,
  c.amount,
  SUM(tcs.labor_cost + tcs.outsource_cost + tcs.parts_cost_bear + tcs.consumable_cost + tcs.expense_cost) AS total_cost,
  SUM(tcs.revenue) AS revenue,
  COUNT(st.id) AS task_count,
  MAX(tcs.updated_at) AS last_updated
FROM contract c
LEFT JOIN service_task st ON st.contract_id = c.id
LEFT JOIN task_cost_summary tcs ON tcs.task_id = st.id
GROUP BY c.id;
```

此查询结果缓存在 Redis `contract:cost:{id}`，TTL 10 分钟；任务关闭时主动失效。

### 4.7 配件承担规则执行

任务出库配件时判断：

```text
if 任务有合同 AND 配件 SKU 不在 exclude_list
   AND 当年已发生该合同配件成本 + 本次 <= limit_amount（若 LIMIT_AMOUNT）
then cost_owner = CONTRACT
else cost_owner = CUSTOMER
```

具体实现见 `08-cost-management.md` §3.2。

## 5. API 契约

### 5.1 合同

- `GET /api/contracts?type=&status=&customerId=&keyword=&page=1&size=20`
  - 列表返回聚合：`costNow`, `costPct`, `forecastProfit`, `forecastPct`
- `GET /api/contracts/{id}` 完整详情，含 instruments/slas/consumables
- `POST /api/contracts` 创建（DRAFT）
- `PUT /api/contracts/{id}` 仅 DRAFT 状态允许
- `POST /api/contracts/{id}/submit-approval`
- `POST /api/contracts/{id}/approve` - 仅 BOSS
- `POST /api/contracts/{id}/reject` Body `{ reason }`
- `POST /api/contracts/{id}/terminate` Body `{ reason, effectiveDate }`
- `POST /api/contracts/{id}/amend` - 变更入口
- `POST /api/contracts/{id}/renew` - 创建续签合同草稿

### 5.2 合同子表

- `GET /api/contracts/{id}/instruments`
- `POST /api/contracts/{id}/instruments` Body `{ items: [...] }` 批量加
- `DELETE /api/contracts/{id}/instruments/{instId}`
- `GET /api/contracts/{id}/slas`
- `PUT /api/contracts/{id}/slas` 替换式保存
- `GET /api/contracts/{id}/consumables`
- `PUT /api/contracts/{id}/consumables` 替换式保存

### 5.3 成本台账

- `GET /api/contracts/{id}/cost-ledger` 返回总览 + 结构 + 月度趋势 + 按仪器 + 工程师工时（用于维保详情页大屏）
- `GET /api/contracts/{id}/forecast` AI 预测年末成本和毛利

### 5.4 扫描件

- `POST /api/contracts/{id}/upload-file` multipart，字段 `fileType` 指定是合同/中标/技术响应
- `POST /api/contracts/ocr-extract` 上传扫描件 → AI 解析建议填充的字段

### 5.5 到期相关

- `GET /api/contracts/expiring?within=60` 即将到期列表

## 6. 前端交互

### 6.1 合同列表

详见主文档 §10.6。列表的 costPct 色带超 85% 红、本月到期色标。

### 6.2 合同详情

8 Tab：基本信息 / 仪器清单 / SLA / 耗材 / 成本台账 / 服务计划 / 关联任务 / 报告。

### 6.3 合同创建向导

```text
步骤 1：基本信息（客户、类型、起止、金额、付款条款）
步骤 2：仪器清单（从客户已有仪器多选 + 逐台配置频率和承担规则）
步骤 3：SLA（默认模板可修改）
步骤 4：耗材清单（可留空）
步骤 5：上传附件（合同、中标、技术响应）
步骤 6：预览与提交
```

步骤 5 之后可选"AI 解析扫描件"填充字段。

## 7. 边界与异常

1. **日期冲突**：end_date <= start_date 拦截
2. **金额校验**：非负、最大 9 位整数
3. **重复仪器**：同合同不能加两次同一仪器，唯一约束保底
4. **状态流转**：非法状态转移返回 `2001` CONTRACT_INVALID_STATUS
5. **删除限制**：只有 DRAFT 可物理删除；其他状态只能终止或取消
6. **仪器所属**：加入清单的仪器必须属于 contract.customer_id（跨客户拦截）
7. **并发激活**：一台仪器不能同时属于两份 ACTIVE AMC；创建/变更时检查 `WHERE instrument_id IN (...) AND status=ACTIVE AND contract_id != self`

## 8. AI 集成点

### 8.1 合同健康度

输入：contract_id
流程：计算时间进度 vs 成本进度、历史故障趋势
输出：健康等级 `NORMAL`/`WARN`/`LOSS` + 原因

### 8.2 年末成本预测

输入：contract_id
算法：基于当前月均成本 + 季节性因子 + 高故障仪器加权
输出：predictedTotalCost, predictedProfit, predictedProfitPct, topRiskFactors

### 8.3 续签建议

输入：contract_id
输出：suggestedPriceAdjust（建议涨幅 %）、riskPoints、talkingPoints

### 8.4 扫描件信息抽取

输入：合同 PDF/图片
输出：建议填入的字段 JSON，需人工确认

## 9. 测试要点

- 合同号唯一性 + 并发生成
- AMC 类型的完整性校验
- 一台仪器多合同激活冲突
- 激活时服务计划自动生成
- 变更日志记录
- 终止对未来任务的影响
- 成本台账缓存失效时序

## 10. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
