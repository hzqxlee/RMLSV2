# 10 · 采购申请

## 1. 概述

**目标**：工程师用手机粘贴电商链接（淘宝/咸鱼/京东/拼多多）发起采购申请，经后勤审核→老板审批→后勤采购→入库的完整链路。

**业务特色**：小公司灵活采购，配件来源杂，二手拆机件常见，不走传统 ERP 供应商主数据。

## 2. 数据模型

### 2.1 `purchase_request` 采购申请

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| request_no | S(30) UK | 是 | 格式 `PR-{yyMM}-{serial}` |
| applicant_id | BI FK | 是 | 申请人（通常 ENGINEER） |
| task_id | BI FK | 否 | 关联任务（紧急配件） |
| req_type | S(20) | 是 | `PARTS`/`CONSUMABLE`/`TOOL`/`OTHER` |
| priority | S(20) | 是 | `URGENT`/`NORMAL` |
| reason | T | 是 | 采购原因 |
| total_estimated | DEC(14,2) | 是 | 基于所有 item 价格之和 |
| total_actual | DEC(14,2) | 否 | 实际采购金额 |
| status | S(30) | 是 | 见 §3 |
| created_at | DT | 是 | |
| reviewed_by | BI | 否 | 后勤 |
| reviewed_at | DT | 否 | |
| review_comment | T | 否 | |
| approved_by | BI | 否 | 老板 |
| approved_at | DT | 否 | |
| approve_comment | T | 否 | |
| rejected_by | BI | 否 | |
| rejected_at | DT | 否 | |
| reject_reason | T | 否 | |
| purchased_by | BI | 否 | 后勤 |
| purchased_at | DT | 否 | |
| purchase_note | T | 否 | 实际采购说明（换了卖家等） |
| arrived_at | DT | 否 | |
| stocked_at | DT | 否 | |
| remark | T | 否 | |

**索引**：`uk_no`、`idx_status`、`idx_applicant`、`idx_task`。

### 2.2 `purchase_request_item` 采购明细

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| request_id | BI FK | 是 | |
| sort | I | 否 | 显示顺序 |
| name | S(200) | 是 | 物料名（工程师填或 AI 解析） |
| spec | S(200) | 否 | |
| qty | DEC(10,2) | 是 | |
| unit | S(20) | 是 | |
| est_unit_price | DEC(10,2) | 是 | 估价 |
| actual_unit_price | DEC(10,2) | 否 | 实际成交价 |
| source_platform | S(20) | 是 | `TAOBAO`/`XIANYU`/`JD`/`PDD`/`OFFLINE`/`OTHER` |
| source_url | S(800) | 否 | 商品链接 |
| source_title | S(500) | 否 | AI 解析的商品标题 |
| source_price | DEC(10,2) | 否 | AI 解析当时的价格 |
| source_snapshot_url | S(500) | 否 | 商品截图存 MinIO |
| seller_name | S(200) | 否 | 店铺或卖家昵称 |
| seller_rating | S(20) | 否 | 评分或信誉 |
| photo_urls | JSON | 否 | 工程师现场拍的参考照片 |
| remark | S(300) | 否 | |
| parts_id | BI | 否 | 入库后关联的 parts（可能新建） |
| received_qty | DEC(10,2) | 否 | 实际到货数量（部分到货场景） |

### 2.3 `purchase_request_approval` 审批/流转日志

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| request_id | BI FK | |
| actor_id | BI | 操作人 |
| actor_role | S(20) | `ENGINEER`/`STAFF`/`BOSS` |
| action | S(20) | `SUBMIT`/`REVIEW`/`APPROVE`/`REJECT`/`PURCHASE`/`ARRIVE`/`STOCK`/`CANCEL`/`AMEND` |
| comment | T | |
| acted_at | DT | |

### 2.4 `purchase_request_item_receipt` 到货登记明细（可选）

一张申请的多个 item 可能分批到货。

| id | request_id | item_id | received_qty | received_at | operator |

## 3. 状态机

```text
PENDING_REVIEW（工程师已提交，等后勤审核）
  ├─[后勤通过]──→ PENDING_APPROVAL
  ├─[后勤要求修改]→ PENDING_REVIEW（退回工程师补充信息，不变状态仅 comment）
  ├─[后勤拒绝]──→ REJECTED
  └─[申请人撤销]→ CANCELLED

PENDING_APPROVAL（老板审批中）
  ├─[老板批准]──→ APPROVED
  ├─[老板拒绝]──→ REJECTED
  └─[撤销]──────→ CANCELLED

APPROVED（已批准，待采购）
  └─[后勤开始采购]→ PURCHASING

PURCHASING（采购中）
  ├─[登记实际价]──→ PURCHASING（保持状态，记 actual_price）
  ├─[到货]────────→ ARRIVED
  └─[采购失败]────→ REJECTED（如卖家缺货）

ARRIVED（已到货，待入库）
  └─[入库完成]──→ STOCKED（终态）

REJECTED / CANCELLED / STOCKED → 终态
```

## 4. 业务规则

### 4.1 提交校验

- 至少 1 个 item
- 每个 item 必须有 name/qty/unit 和 （链接+AI解析 或 est_unit_price+照片）
- 链接解析失败降级：工程师手填字段 + 上传商品截图

### 4.2 链接解析服务

后端提供 `/api/procurement/parse-link` POST Body `{ url }`：

- 识别平台（TAOBAO/XIANYU/JD/PDD）
- 调用对应解析策略（Playwright 模拟浏览器、或官方 API、或第三方聚合）
- 返回：`{ title, price, sellerName, sellerRating, mainImageUrl, platform }`
- 失败返回：`{ platform: identified, error: '...' }`

实现细节：

- 淘宝/咸鱼有反爬，使用自动化浏览器+登录态（维护一个专用商城账号）
- 图片存本地 MinIO（避免原 URL 过期）
- 每个链接缓存解析结果 24h

### 4.3 后勤审核职责

- 检查原因合理性
- 检查是否重复申请（近 30 天类似物料）
- 可合并同类项
- 如需价格商议，与工程师/卖家沟通后更新 est_unit_price
- 若明显合理且紧急，可"后勤直批"跳过老板（金额 < 系统参数 `STAFF_DIRECT_APPROVE_LIMIT`，默认 ¥500）

### 4.4 老板审批

- 老板在 App 收到推送
- 查看申请全文 + 商品卡 + 审批流
- 批准/拒绝 + 评论
- 批准后自动通知后勤采购

### 4.5 后勤实际采购

- 可替换更优卖家（需记 purchase_note）
- 登记 actual_unit_price 和 total_actual
- 实际金额超 est 10% 以上要回请老板二次确认

### 4.6 到货与入库

- 到货登记：确认每个 item 的 received_qty
- 部分到货：状态仍 ARRIVED，可多次登记
- 全部到货后入库：`POST /api/purchase-requests/{id}/stock`
  - 为每个 item 生成 inventory_flow(IN, purchase_request_id)
  - 若 item.parts_id 为空，新建 parts 主档并关联
  - 状态 → STOCKED

### 4.7 退回/取消

- PENDING_REVIEW 状态申请人可撤销
- 后勤审核后可由后勤退回但申请人修改后重新提交（保持同一 request_no）

### 4.8 报表

- 月度采购汇总（金额、笔数、平台分布）
- 工程师申请排行
- 采购周期（提交 → 到货）均值

## 5. API 契约

### 5.1 申请

- `POST /api/purchase-requests` 创建
- `GET /api/purchase-requests?status=&applicant=&platform=&from=&to=&priority=&keyword=&page=`
- `GET /api/purchase-requests/{id}`
- `PUT /api/purchase-requests/{id}` 修改（仅 PENDING_REVIEW）
- `POST /api/purchase-requests/{id}/cancel`

### 5.2 明细

- `POST /api/purchase-requests/{id}/items` 添加
- `DELETE /api/purchase-requests/{id}/items/{itemId}`
- `PUT /api/purchase-requests/{id}/items/{itemId}`

### 5.3 流转

- `POST /api/purchase-requests/{id}/submit` 工程师提交（PENDING_REVIEW）
- `POST /api/purchase-requests/{id}/review-approve` 后勤审核通过
- `POST /api/purchase-requests/{id}/review-reject`
- `POST /api/purchase-requests/{id}/request-more-info` 后勤要求补充信息
- `POST /api/purchase-requests/{id}/approve` 老板批准
- `POST /api/purchase-requests/{id}/reject` 老板拒绝
- `POST /api/purchase-requests/{id}/start-purchase` 后勤开始采购
- `POST /api/purchase-requests/{id}/register-purchase` Body `{ items: [{itemId, actualUnitPrice}], note }`
- `POST /api/purchase-requests/{id}/register-arrival` Body `{ items: [{itemId, receivedQty}] }`
- `POST /api/purchase-requests/{id}/stock` 入库完成

### 5.4 链接解析

- `POST /api/procurement/parse-link` Body `{ url }` → 解析结果
- `POST /api/procurement/upload-snapshot` multipart → 保存商品截图（链接解析失败兜底）

### 5.5 审批流水

- `GET /api/purchase-requests/{id}/approvals`

## 6. 前端交互

### 6.1 工程师 App 新建

主文档 §10.11.5。关键：粘贴链接立刻解析 → 预览卡片 → 填数量 + 拍图。

### 6.2 后勤 Web 列表

主文档 §10.9。展开行查看商品详情 + 审批流 + 操作按钮。

### 6.3 老板 App 审批

推送消息 → 打开审批页：

- 顶部：申请人、原因、金额、紧急度
- 商品卡片列表（同 Web 展开行）
- 审批流
- [批准] [拒绝（填原因）] 按钮

## 7. 边界与异常

1. **链接过期**：24h 后原 URL 可能失效，因此必须截图保存
2. **多平台混合**：一份申请可包含淘宝+咸鱼+京东（UI 支持，后端无限制）
3. **同物重复**：item 级允许同物分平台（比价），后勤选最优；系统不合并
4. **申请人离职**：仍保留历史申请，但不能新建
5. **已批未采**：APPROVED 状态 30 天未采购自动过期 REJECTED（系统参数）
6. **采购部分到货**：允许多次 register-arrival，全部完成后才能 stock

## 8. AI 集成点

### 8.1 链接解析（核心能力）

- 自有解析服务 + LLM 后处理（标题规整、价格数字提取）
- 输入 URL → 输出 `{title, price, seller, rating, image}`
- 解析失败日志 → 定期训练/改进策略

### 8.2 商品合理性判断

后勤审核时 AI 可提示：

- 近 30 天类似物料 → 疑似重复申请
- 同类商品均价 → 当前价格是否偏高
- 卖家评分 < 3 → 建议更换

### 8.3 类目自动识别

根据商品标题 AI 判断 req_type 和未来匹配的 parts.category。

## 9. 测试要点

- 三种平台链接解析成功率
- 解析失败降级流程
- 审批链完整（申请→后勤→老板→采购→到货→入库）
- 小额直批分支
- 部分到货
- inventory 入库联动
- 图片存储与 URL 过期处理

## 10. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
