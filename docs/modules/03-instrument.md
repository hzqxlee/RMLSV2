# 03 · 仪器与型号主数据

## 1. 概述

**目标**：

1. 仪器档案的全生命周期管理（建档、贴码、维护履历、健康度、归档）
2. 型号主数据作为知识库的"结构化骨架"，为诊断 Agent 提供型号级上下文

**关键能力**：

- **每台仪器一个唯一二维码**（扫码报修入口）
- **健康度**基于故障频率、使用年限、维护记录计算
- **型号主数据**集中管理同型号的标准巡检项/PM 项/手册/典型故障案例

## 2. 数据模型

### 2.1 `instrument` 仪器档案

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| qr_code | S(64) UK | 是 | 系统生成，格式 `RMS-{shortid}`，如 `RMS-7F3A2B1C` |
| qr_url | S(500) | 是 | 完整小程序码 URL，含参数便于扫码跳转 |
| customer_id | BI FK | 是 | |
| site_id | BI FK | 是 | |
| brand | S(100) | 是 | |
| model | S(100) | 是 | |
| model_master_id | BI FK | 否 | 关联到 `instrument_model` 主数据；未关联时允许 null 但提示 |
| serial_no | S(100) | 否 | 出厂序列号 |
| category | S(50) | 是 | 枚举字典：色谱-气相/色谱-液相/光谱/质谱/天平/电化学/其他 |
| asset_no | S(100) | 否 | 客户资产编号 |
| manufacture_date | D | 否 | 出厂日期 |
| purchase_date | D | 否 | 采购日期 |
| put_into_service_date | D | 否 | 投用日期 |
| warranty_status | S(20) | 否 | 枚举：`IN_AMC`（AMC 覆盖）/`ORIGINAL_WARRANTY`（原厂质保内）/`OUT_OF_WARRANTY`（过保）/`UNKNOWN`，冗余字段由合同引擎刷新 |
| current_contract_id | BI FK | 否 | 当前有效 AMC 合同（异步刷新） |
| health_score | I | 是 | 0-100，默认 100，每日批处理刷新 |
| health_updated_at | DT | 否 | |
| last_service_at | DT | 否 | 最近任务完成时间（冗余，任务关闭时回写） |
| total_repairs | I | 是 | 累计维修次数，默认 0 |
| total_inspections | I | 是 | 累计巡检次数，默认 0 |
| total_pms | I | 是 | 累计 PM 次数，默认 0 |
| qr_printed | TI | 是 | 是否已贴码，默认 0 |
| qr_printed_at | DT | 否 | |
| status | TI | 是 | 1=在用 0=归档 |
| remark | T | 否 | |
| created_by | BI | 是 | |
| created_at | DT | 是 | |
| updated_at | DT | 是 | |

**索引**：`uk_qr_code`、`idx_customer`、`idx_site`、`idx_model_master`、`idx_brand_model (brand, model)`、`idx_status`。

### 2.2 `instrument_file` 仪器附件

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| instrument_id | BI FK | |
| file_type | S(30) | 枚举：`NAMEPLATE`/`MANUAL`/`CERTIFICATE`/`OTHER` |
| file_name | S(200) | |
| file_url | S(500) | MinIO URL |
| file_size | BI | 字节 |
| mime_type | S(100) | |
| uploaded_by | BI | |
| uploaded_at | DT | |

### 2.3 `instrument_model` 型号主数据（核心）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| brand | S(100) | 是 | |
| model | S(100) | 是 | |
| category | S(50) | 是 | |
| display_name | S(200) | 否 | 冗余便于搜索 |
| recommended_inspection_freq | I | 否 | 推荐巡检频次/年 |
| recommended_pm_freq | I | 否 | 推荐 PM 频次/年 |
| manual_file_id | BI FK | 否 | 指向 `knowledge_doc`（手册） |
| typical_fault_tags | JSON | 否 | 常见故障标签数组 `["点火故障", "泵压不稳"]` |
| avg_repair_hours | DEC(5,2) | 否 | 历史平均维修工时 |
| avg_repair_cost | DEC(10,2) | 否 | 历史平均维修成本 |
| created_at | DT | 是 | |
| updated_at | DT | 是 | |

**唯一约束**：`uk_brand_model (brand, model)`

### 2.4 `instrument_model_inspection_item` 型号-标准巡检项

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| model_master_id | BI FK | |
| item_name | S(200) | 检查项 |
| item_type | S(20) | `VISUAL`/`MEASURE`/`OPERATION`/`CONSUMABLE` |
| expected_result | S(300) | 合格标准 |
| measure_unit | S(20) | 测量项单位 |
| measure_range | S(50) | 合格范围 |
| sort | I | 显示顺序 |
| required | TI | 是否必检 |

### 2.5 `instrument_model_pm_item` 型号-标准 PM 项

结构与 inspection_item 类似，单独一张表以区分巡检（轻）与 PM（深度维护）。

### 2.6 `instrument_health_log` 健康度变更日志

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| instrument_id | BI FK | |
| score_before | I | |
| score_after | I | |
| change_reason | S(200) | 如 "3 个月内 2 次维修 -10" |
| computed_at | DT | |

## 3. 业务规则

### 3.1 二维码生成

- 创建仪器时即生成 `qr_code`（8 位十六进制，避免顺序可猜）
- `qr_url` 格式：`https://domain/wx/mp/?scene={qr_code}`（scene 参数给小程序识别）
- 批量打印：调用 `/api/instruments/qr/batch` 生成 PDF，每页 N 个二维码 + 仪器名 + SN
- 工程师贴码后在 App 标记"已贴码" → `qr_printed=1`

### 3.2 健康度计算规则

每日 03:00 批处理，规则（可在系统参数中配置权重）：

```text
起始分 = 100
减分项：
  - 近 30 天故障：每次 -5
  - 近 90 天故障：每次 -3
  - 近 365 天故障：每次 -1
  - 超过 PM 周期未 PM：每超 1 个月 -2
  - 使用年限 > 10 年：起始再 -10
  - 客户回访评分 < 3 星：-5
加分项：
  - 近 90 天完成 PM：+5
  - 近 90 天完成全部巡检：+3

下限 0，上限 100
```

每次变更写 `instrument_health_log`，便于审计。

### 3.3 warranty_status 刷新

触发时机：

- 合同签订/激活/到期/终止
- 仪器加入/移出合同仪器清单
- 每日批处理兜底

规则：

- 若仪器存在 `status=ACTIVE` 的 AMC 合同且未过期 → `IN_AMC`
- 否则若 `purchase_date` 在原厂质保内（默认 1 年，可配）→ `ORIGINAL_WARRANTY`
- 否则 → `OUT_OF_WARRANTY`

### 3.4 型号关联

- 新建仪器时前端智能推荐已有 `instrument_model`（按 brand+model 精确匹配，未命中则模糊匹配）
- 若无匹配，创建仪器的同时可选"创建型号主数据"向导
- 一旦关联，后续同品牌同型号的仪器都会自动带出 model_master_id

### 3.5 归档

- 必须无进行中任务
- 必须不在任何有效合同的仪器清单里
- 归档后健康度计算跳过

## 4. API 契约

### 4.1 仪器

- `GET /api/instruments?keyword=&brand=&category=&customerId=&siteId=&warrantyStatus=&health=&qrPrinted=&page=1&size=20`
- `GET /api/instruments/{id}` - 详情含关联型号主数据
- `POST /api/instruments` - 创建（可选附件上传）
- `PUT /api/instruments/{id}`
- `POST /api/instruments/{id}/archive`
- `POST /api/instruments/qr/batch` Body `{ ids: [1,2,3], pagePerInstrument: 2 }` → 返回 PDF URL
- `POST /api/instruments/{id}/mark-qr-printed` → qr_printed=1
- `POST /api/instruments/batch-import` 文件上传 Excel → 返回导入结果（成功/失败行）
- `POST /api/instruments/ocr-nameplate` 上传铭牌照片 → 返回 OCR 解析的品牌/型号/序列号建议

### 4.2 型号主数据

- `GET /api/instrument-models?keyword=&category=&page=1&size=20`
- `GET /api/instrument-models/{id}` 含巡检项、PM 项、案例数、手册
- `POST /api/instrument-models`
- `PUT /api/instrument-models/{id}`
- `POST /api/instrument-models/{id}/inspection-items` - 批量保存巡检项
- `POST /api/instrument-models/{id}/pm-items`
- `POST /api/instrument-models/{id}/upload-manual`

### 4.3 仪器履历

- `GET /api/instruments/{id}/service-history?type=REPAIR/INSPECTION/PM&page=1` - 聚合所有 service_task
- `GET /api/instruments/{id}/health-log` - 健康度变化时间线

### 4.4 扫码

- `GET /api/public/qr/{qrCode}` - 无需鉴权，返回仪器摘要（用于小程序首屏，但客户端鉴权后再拉合同信息）

## 5. 前端交互

### 5.1 仪器管理列表

详见主文档 §10.5。顶部四卡、品牌分布、型号级 AI、主列表、型号主数据卡。

### 5.2 仪器详情抽屉

- 基本信息、附件、履历（按类型分 Tab）
- 健康度趋势图
- 关联型号主数据快捷入口

### 5.3 建档向导

```text
步骤 1：扫/拍铭牌 → OCR 识别 → 建议品牌/型号/SN
步骤 2：选客户/站点
步骤 3：确认型号主数据关联（命中则显示，未命中询问是否新建）
步骤 4：补充资产编号、日期、附件
步骤 5：生成二维码
```

## 6. 边界与异常

1. **SN 非唯一**：同型号不同客户可能 SN 冲突（克隆铭牌等），不强制全局唯一，仅建议
2. **OCR 识别失败**：允许跳过，手动填写；失败率计入 AI 监控
3. **型号主数据冲突**：两条记录 brand+model 相同但 category 不同 → 拦截，提示合并
4. **批量导入**：Excel 行级校验，部分失败部分成功，返回详细错误表
5. **二维码重复**：虽然 uk 约束，但仍保留重生成接口（仅 BOSS 可用，用于应急）

## 7. AI 集成点

### 7.1 铭牌 OCR

服务：PaddleOCR + LLM 后处理纠错
输入：图片
输出：`{ brand, model, serialNo, confidence: 0.92 }`，置信度 < 0.7 标黄提醒人工校对

### 7.2 型号级洞察

输入：`instrument_model_id`
流程：聚合该型号所有仪器的故障历史、健康度分布、配件使用TOP
输出：`{ commonFaults: [...], partSuggestion: [...], attentionPoints: [...] }`

### 7.3 客户仪器画像

见 `02-customer.md` §7。

## 8. 测试要点

- 二维码唯一性、碰撞重试
- 批量打印 PDF 排版正确（含 SN/客户）
- 健康度计算规则边界（新仪器、长期未服务、负分保护）
- OCR 识别各品牌铭牌
- 归档阻断（有任务时）
- 跨客户 SN 相同的允许

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
