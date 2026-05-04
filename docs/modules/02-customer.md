# 02 · 客户与站点

## 1. 概述

**目标**：维护客户主档、站点、联系人，作为所有业务数据的根。

**特点**：客户几乎全是政府单位，建档后稳定，变更不频繁但字段完整性要求高（信用代码、开票信息、行政级别影响财务与合规）。

**上游**：无。**下游**：仪器、合同、服务任务、财务。

## 2. 数据模型

### 2.1 `customer` 客户主档

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| name | S(200) | 是 | 政府单位全称；新增时校验是否与已有客户近似（编辑距离 <3 提醒） |
| short_name | S(80) | 否 | 简称，用于 UI 列表显示 |
| credit_code | S(50) UK | 是（AMC客户） | 统一社会信用代码 18 位 |
| customer_level | S(20) | 否 | 枚举：`PROVINCE`/`CITY`/`DISTRICT`/`TOWN`/`OTHER` |
| industry | S(50) | 否 | 枚举：`INSPECTION`/`CDC`/`AGRI`/`HOSPITAL`/`METROLOGY`/`UNIVERSITY`/`OTHER` |
| region | S(50) | 否 | 行政区划编码（GB/T 2260），如 `440100`=广州 |
| region_name | S(100) | 否 | 冗余便于显示 |
| address | S(300) | 否 | 主地址（收件/开票用） |
| invoice_title | S(200) | 否 | 开票抬头，默认=name |
| invoice_tax_no | S(50) | 否 | 税号，默认=credit_code |
| invoice_bank | S(200) | 否 | 开户行 |
| invoice_account | S(50) | 否 | 开户账号 |
| invoice_phone | S(20) | 否 | 开票电话 |
| invoice_address | S(300) | 否 | 开票地址 |
| first_service_year | I | 否 | 首次服务年份（用于客户关系年限统计）|
| total_contract_amount | DEC(14,2) | 否 | 历史累计合同金额（冗余，异步计算）|
| status | TI | 是 | 1=活跃 0=归档，默认 1 |
| remark | T | 否 | |
| created_by | BI | 是 | |
| created_at | DT | 是 | |
| updated_at | DT | 是 | |

**索引**：`idx_name` 前缀索引 16 位；`idx_credit_code`；`idx_region`；`idx_industry`。

### 2.2 `customer_contact` 联系人

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| customer_id | BI FK | 是 | |
| name | S(50) | 是 | |
| position | S(50) | 否 | 职务/职称 |
| phone | S(20) | 是 | 手机号，同客户内唯一 |
| phone2 | S(20) | 否 | 座机 |
| email | S(100) | 否 | |
| wx_openid | S(100) | 否 | 绑定小程序后写入 |
| is_primary | TI | 是 | 是否主联系人，默认 0 |
| can_approve | TI | 否 | 是否可在小程序签字验收 |
| sort | I | 否 | |
| status | TI | 是 | 1=有效 0=离职 |
| created_at | DT | 是 | |

**约束**：同一 customer 下 `phone` 唯一；`is_primary=1` 的联系人每客户有且仅有一个（变更时触发器自动反转其他行）。

### 2.3 `customer_site` 站点

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| customer_id | BI FK | 是 | |
| name | S(100) | 是 | 站点名（如"一楼色谱室"）|
| code | S(30) | 否 | 站点编码（若客户有编号体系）|
| address | S(300) | 是 | 站点详细地址 |
| lng | DEC(10,6) | 否 | 经度（WGS84）|
| lat | DEC(10,6) | 否 | 纬度 |
| contact_id | BI FK | 否 | 站点主联系人 |
| access_note | T | 否 | 门禁/进入要求（是否预约、进门方向、注意事项）|
| floor | S(20) | 否 | 楼层（运输时需要）|
| status | TI | 是 | 1=有效 0=归档 |
| created_at | DT | 是 | |

**索引**：`idx_customer`；`idx_geo (lng, lat)` 便于路线优化查询。

## 3. 业务规则

### 3.1 创建客户

1. 必填：name、credit_code（AMC 客户必填，其他建议填）、address
2. 新增时调用查重：`SELECT id FROM customer WHERE MATCH(name) AGAINST (? IN NATURAL LANGUAGE MODE)`（或基于编辑距离服务）
3. 如相似度 >0.8 提示"是否为已存在客户 XX 的关联？"
4. 默认创建 1 个站点：名字="主楼"，地址=客户 address（可修改）
5. 默认创建 1 个联系人（从创建表单的"主联系人"字段拆出）is_primary=1

### 3.2 开票信息继承

财务模块生成发票时，默认按该客户 `invoice_*` 字段填充，可在开票时修改但不回写 customer 主档。

### 3.3 归档客户

- 客户必须无任何"进行中合同"才能归档
- 归档后相关数据仍可查看，但不可新建任务/合同
- 对应联系人 status=0、站点 status=0

### 3.4 站点地理位置

- 新建站点时，若未填 lng/lat，调用后端地图服务（高德/腾讯，私有化可用 Nominatim 本地部署）反查
- 失败不阻塞保存，但标记 `geo_coded=0`（可异步补）

## 4. API 契约

### 4.1 客户

- `GET /api/customers?keyword=&region=&industry=&status=&page=1&size=20`
  - 返回扩展字段：`instrumentCount`, `activeContractCount`, `overdueReceivable`, `monthPendingTasks`（异步计算字段，可能带 5 分钟缓存）
- `GET /api/customers/{id}` - 详情
- `POST /api/customers` - 创建
- `PUT /api/customers/{id}` - 更新
- `POST /api/customers/{id}/archive` - 归档
- `POST /api/customers/search-similar` Body `{ name }` - 查重

### 4.2 联系人

- `GET /api/customers/{id}/contacts`
- `POST /api/customers/{id}/contacts`
- `PUT /api/contacts/{id}`
- `DELETE /api/contacts/{id}`
- `POST /api/contacts/{id}/set-primary`

### 4.3 站点

- `GET /api/customers/{id}/sites`
- `POST /api/customers/{id}/sites`
- `PUT /api/sites/{id}`
- `POST /api/sites/{id}/archive`
- `POST /api/sites/{id}/geocode` - 触发地理反查

## 5. 前端交互

### 5.1 客户列表页

详见主文档 §10.4。列表显示的 instrumentCount/activeContractCount 等字段是跨表聚合，通过 `GET /api/customers` 返回（后端用单次 JOIN 或 left join subquery）。

### 5.2 客户详情页

多 Tab：基本信息 / 站点 / 联系人 / 仪器清单 / 合同 / 历史任务 / 应收账款。

每个 Tab 独立 API，前端懒加载。

### 5.3 仪器清单 Tab

虽然在本模块页面展示，但数据来源是 `03-instrument.md` 的仪器表，通过 customer_id 过滤。

## 6. 边界与异常

1. **信用代码合法性**：18 位校验（前 17 位数字/字母，最后一位校验位）
2. **电话号码**：中国大陆手机号 1[3-9]\d{9}；座机 0xx-xxxxxxxx
3. **并发编辑**：客户、联系人、站点使用 `version` 乐观锁字段
4. **删除保护**：customer_contact/site 不允许物理删除（会破坏历史任务的外键），仅允许 status=0

## 7. AI 集成点

- **客户健康提示**（仪表板）：Agent 读取当前客户的合同、任务、应收数据，生成风险提示
- **客户画像**（客户详情"仪器清单"Tab）：Agent 读取所有仪器的故障历史与健康度，生成整体画像

输入：customer_id
输出：结构化建议 `{ risks: [{level, text, action}], opportunities: [...] }`

## 8. 测试要点

- 信用代码查重
- 归档前合同/任务的阻断
- 主联系人唯一性
- 站点 GPS 反查失败降级
- 分页大客户量性能（10万客户）

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
