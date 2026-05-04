# 09 · 库存管理

## 1. 概述

**目标**：配件与耗材的入库、出库、盘点、安全库存预警。与任务（出库归任务）、采购申请（入库来自采购）、成本管理（成本归属）深度联动。

## 2. 数据模型

### 2.1 `parts` 配件主档

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| sku | S(50) UK | 是 | 系统生成或手工：`P-{category}-{seq}` |
| name | S(200) | 是 | |
| brand | S(100) | 否 | |
| model_compatibility | JSON | 否 | 兼容的仪器型号 `["HP6890", "6890A"]` |
| category | S(50) | 是 | 字典：色谱-气相/液相/光谱/... |
| spec | S(200) | 否 | 规格说明 |
| unit | S(20) | 是 | 个/套/根/... |
| safety_stock | I | 是 | 安全库存，默认 0 |
| last_purchase_price | DEC(10,2) | 否 | 最近采购价（参考） |
| avg_price | DEC(10,2) | 否 | 加权平均成本（出库/成本用） |
| photo_url | S(500) | 否 | |
| remark | T | 否 | |
| status | TI | 是 | 1=启用 0=停用 |
| created_at | DT | 是 | |

### 2.2 `consumable` 耗材主档

结构同 parts，单独表以区分业务（耗材适用消耗品，按客户合同自付；配件是可能承担的硬件）。

| sku | S(50) UK | `C-xxx-xxx` |

### 2.3 `inventory` 库存（按仓库）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| item_type | S(20) | `PARTS`/`CONSUMABLE` |
| item_id | BI | 指向 parts.id 或 consumable.id |
| warehouse | S(50) | 仓库编码（起步只有 `MAIN`） |
| qty | DEC(10,2) | 当前数量 |
| reserved_qty | DEC(10,2) | 已占用未出库（任务领料占用） |
| available_qty | DEC(10,2) | = qty - reserved_qty（触发器维护） |
| avg_cost | DEC(10,2) | 加权平均（每次入库重算） |
| last_in_at | DT | |
| last_out_at | DT | |
| updated_at | DT | |

**唯一约束**：`uk_item_warehouse (item_type, item_id, warehouse)`

### 2.4 `inventory_flow` 出入库流水

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| item_type | S(20) | 是 | `PARTS`/`CONSUMABLE` |
| item_id | BI | 是 | |
| flow_type | S(20) | 是 | `IN`（入库）/`OUT`（出库）/`ADJUST`（盘点调整）/`TRANSFER`（调拨） |
| qty | DEC(10,2) | 是 | 正数；类型决定增减 |
| unit_price | DEC(10,2) | 是 | 入库=采购单价；出库=当时 avg_cost |
| total_amount | DEC(10,2) | 是 | qty * unit_price |
| warehouse | S(50) | 是 | |
| ref_type | S(20) | 否 | 关联来源：`PURCHASE`/`TASK`/`ADJUST`/`MANUAL` |
| purchase_request_id | BI FK | 否 | 入库关联采购申请 |
| task_id | BI FK | 否 | 出库关联任务 |
| cost_owner | S(20) | 否 | 出库时标注：`CONTRACT`（我方承担）/`CUSTOMER`（客户自付）/`PURCHASE`/`ADJUST` |
| operator | BI | 是 | 操作人 |
| remark | S(300) | 否 | |
| created_at | DT | 是 | |

**索引**：`idx_item (item_type, item_id, created_at)`、`idx_task`、`idx_purchase_request`。

### 2.5 `inventory_stocktaking` 盘点记录

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| warehouse | S(50) | |
| taker_id | BI | |
| started_at | DT | |
| finished_at | DT | |
| status | S(20) | `ONGOING`/`FINISHED` |
| remark | T | |

### 2.6 `inventory_stocktaking_item` 盘点明细

| item_id | expected_qty | actual_qty | diff_qty | cost_impact | adjust_flow_id |
| --- | --- | --- | --- | --- | --- |

## 3. 业务规则

### 3.1 入库

触发场景：

- 采购到货 → inventory_flow IN + 关联 purchase_request_id
- 盘盈调整 → ADJUST
- 调拨 → TRANSFER

入库时：

```pseudo
insert inventory_flow(IN, qty, unit_price)
inventory.qty += qty
// 加权平均
inventory.avg_cost = (old_qty * old_avg_cost + in_qty * in_price) / (old_qty + in_qty)
inventory.last_in_at = now
if item is new：新建 parts/consumable 主档
```

### 3.2 出库

触发场景：

- 任务领料 → inventory_flow OUT + task_id + cost_owner
- 盘亏调整 → ADJUST（负差额）
- 调拨 → TRANSFER

出库时：

```pseudo
check inventory.available_qty >= qty, 否则告警但不硬阻塞（业务现实：可能需要追入库）
insert inventory_flow(OUT, qty, unit_price=avg_cost)
inventory.qty -= qty
inventory.last_out_at = now
// avg_cost 不变
```

### 3.3 占用（预留）

任务诊断完确定需要配件 → 可"预留"但暂不出库：

```pseudo
inventory.reserved_qty += qty
// 实际出库时 reserved_qty -= qty, qty -= qty
```

二期实现，MVP 不必须。

### 3.4 安全库存预警

每日 07:00 批处理：

```sql
SELECT item_id FROM inventory i
JOIN parts p ON p.id = i.item_id AND i.item_type='PARTS'
WHERE i.qty < p.safety_stock;
```

生成"补货建议"列表推送后勤。

AI 补货建议额外基于：

- 近 3 月出库量
- 合同在管同型号仪器数量
- 历史采购周期

### 3.5 盘点

- STAFF 发起盘点 → 系统锁定相关 SKU 出库
- 逐项录入实盘数 → 系统对比账面
- 有差额的生成 ADJUST flow
- 差额金额需 BOSS 审批

### 3.6 与任务成本的联动

每次出库时自动：

- 写 task_parts_usage 或 task_consumable_usage（通过 inventory_flow_id 关联）
- 触发 task_cost_summary 重算

## 4. API 契约

### 4.1 主档

- `GET /api/parts?keyword=&brand=&category=&stockStatus=&page=`
- `POST /api/parts`
- `PUT /api/parts/{id}`
- 同样一套 `/api/consumables/*`

### 4.2 库存

- `GET /api/inventory?itemType=&warehouse=&belowSafety=1&page=`
- `GET /api/inventory/{itemType}/{itemId}` 单品库存 + 最近流水

### 4.3 流水

- `GET /api/inventory/flows?itemType=&itemId=&flowType=&from=&to=&page=`
- `POST /api/inventory/in` Body `{ itemType, itemId|newItem{...}, qty, unitPrice, warehouse, refType, purchaseRequestId? }`
- `POST /api/inventory/out` Body `{ itemType, itemId, qty, warehouse, taskId, costOwner }`
- `POST /api/inventory/adjust` Body `{ itemType, itemId, targetQty, reason }` (BOSS 审批)
- `POST /api/inventory/transfer` 二期

### 4.4 盘点

- `POST /api/stocktaking` 发起
- `GET /api/stocktaking/{id}/items`
- `PUT /api/stocktaking/{id}/items/{itemId}` 录入实盘
- `POST /api/stocktaking/{id}/finish` 完成盘点 + 生成差异调整

### 4.5 AI 补货

- `GET /api/inventory/restock-suggestions` 返回建议列表

## 5. 前端交互

主文档 §10.9，4 Tab：采购申请 / 配件库存 / 耗材库存 / 出入库流水。

## 6. 边界与异常

1. **负库存**：允许短暂（有时会先领后补），但超过 7 天未平账触发 BOSS 告警
2. **单价 0**：入库单价为 0（赠送、样品）允许，avg_cost 会拉低；可标 `is_free=1`
3. **SKU 合并**：两条 SKU 实为同一物料 → BOSS 可合并，流水重写 item_id
4. **多仓库**：一期只 MAIN；二期多仓 → 调拨流水
5. **出库无库存**：硬阻止还是告警：MVP 选"告警+继续"，业务现实

## 7. AI 集成点

### 7.1 补货建议

输入：当前库存 + 近 90 天出库 + 在管仪器分布
输出：`[{itemId, suggestedQty, urgency, reason}]`

### 7.2 SKU 智能归并

新建 parts 时 AI 判断与已有 SKU 是否同物，防止重复建档。

## 8. 测试要点

- 加权平均成本计算准确（多次入库跨单价）
- 出库后的 avg_cost 不变
- 安全库存预警
- 盘点差异生成 ADJUST flow
- 任务关闭后出库是否回滚（不应回滚，盘亏处理）

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
