# 15 · 系统管理

## 1. 概述

**目标**：提供字典、参数、审计、通知等系统级能力。

## 2. 数据模型

### 2.1 `dict_type` 字典类型

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| code | S(50) UK | 字典编码，如 `TASK_TYPE`/`PRIORITY`/`CUSTOMER_LEVEL` |
| name | S(100) | |
| description | T | |
| is_system | TI | 1=系统内置不可删 |

### 2.2 `dict_item` 字典项

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| type_code | S(50) | FK dict_type.code |
| value | S(100) | 存储值（英文枚举）|
| label | S(100) | 显示名 |
| sort | I | |
| is_default | TI | |
| parent_value | S(100) | 级联（如区域） |
| extra | JSON | 扩展属性 |
| status | TI | |

### 2.3 `sys_param` 系统参数

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| key | S(100) UK | |
| value | T | JSON 或字符串 |
| value_type | S(20) | `STRING`/`NUMBER`/`BOOLEAN`/`JSON` |
| description | T | |
| is_system | TI | 内置不可删 |
| updated_by | BI | |
| updated_at | DT | |

**预设参数示例**：

| key | 默认值 | 说明 |
| --- | --- | --- |
| `TRAVEL_TIME_CHARGEABLE` | false | 在途时间是否计入工时 |
| `STAFF_DIRECT_APPROVE_LIMIT` | 500 | 后勤直批上限 |
| `APPROVED_PURCHASE_EXPIRE_DAYS` | 30 | 已批未采过期天数 |
| `EXPENSE_AUTO_APPROVE_LIMIT` | 50 | 差旅小额自动批 |
| `HEALTH_SCORE_WEIGHTS` | {...} | 健康度规则权重 |
| `DISPATCH_SCORE_WEIGHTS` | {...} | 调度打分权重 |
| `CONTRACT_RENEWAL_REMIND_DAYS` | 60 | 到期前提醒天数 |
| `AI_MODEL_VERSION` | "qwen2.5-32b-20260315" | 锁定模型版本 |

### 2.4 `audit_log` 审计日志

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| user_id | BI | |
| username | S(50) | 冗余便于查 |
| action | S(50) | 动作，如 `contract.approve` |
| target_type | S(50) | 目标类型 |
| target_id | BI | |
| before_val | JSON | 变更前 |
| after_val | JSON | 变更后 |
| ip | S(50) | |
| user_agent | S(300) | |
| trace_id | S(100) | |
| created_at | DT | |

**索引**：`idx_user_time (user_id, created_at)`、`idx_target (target_type, target_id)`。

**记录策略**：

- 所有写操作（POST/PUT/DELETE）都进审计日志
- 字段级 before/after 对比（用 @Auditable 注解声明关心的字段）
- 保留 3 年，之后归档到冷存

### 2.5 `notification` 通知

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| user_id | BI | 目标用户 |
| channel | S(20) | `INAPP`/`SMS`/`WECHAT`/`EMAIL` |
| category | S(50) | `TASK_ASSIGNED`/`SLA_ALERT`/`APPROVAL`/`REPORT_READY`/`SYSTEM` |
| title | S(200) | |
| content | T | |
| payload | JSON | 跳转参数 |
| is_read | TI | |
| read_at | DT | |
| sent_at | DT | |
| created_at | DT | |

### 2.6 `notification_template` 通知模板

| code | channel | title_tpl | content_tpl | description |

### 2.7 `holiday` 节假日

| date | name | type | （LEGAL/COMPANY） |

用于服务计划铺排避开节假日、SLA 时钟暂停。

## 3. 业务规则

### 3.1 字典使用

前端启动时一次性拉取所有字典缓存；字典变更由后台通知客户端刷新（WebSocket 或轮询版本号）。

### 3.2 参数热更新

关键参数变更后无需重启：

- 监听表变更（binlog 或轮询）
- 应用层缓存按 TTL 刷新（5 min）
- 影响重算的参数（如 HEALTH_SCORE_WEIGHTS）变更需手动触发重算 Job

### 3.3 审计完整性

- 使用 AOP 拦截，对打 `@Auditable` 的方法自动记录
- 敏感操作（删除、审批、权限变更）必须记录
- 日志只 append，不允许改/删（MySQL 权限层面 + 应用层面）

### 3.4 通知分发

- 任务派工 → 工程师 App 推送 + 站内消息
- SLA 预警 → 后勤 + 老板双通道（App + 短信可选）
- 老板审批 → App 推送
- 客户报告就绪 → 小程序订阅消息
- 消息降级：App 未打开 → 短信兜底（重要通知）

### 3.5 节假日

- 每年 11 月导入下年度法定节假日
- 支持公司级节假日（统一休假）
- 服务计划铺排、SLA 计算自动避开

## 4. API 契约

### 4.1 字典

- `GET /api/dict/all` - 全量
- `GET /api/dict/{typeCode}` - 单类型
- `POST /api/dict/types`（BOSS）
- `POST /api/dict/items`
- `PUT /api/dict/items/{id}`

### 4.2 参数

- `GET /api/sys-params?key=&prefix=`
- `PUT /api/sys-params/{key}` Body `{ value }` (BOSS)

### 4.3 审计

- `GET /api/audit-logs?userId=&action=&targetType=&targetId=&from=&to=&page=` (BOSS)
- `GET /api/audit-logs/{id}`

### 4.4 通知

- `GET /api/notifications?isRead=&category=&page=`
- `POST /api/notifications/{id}/read`
- `POST /api/notifications/read-all`
- `GET /api/notifications/unread-count`

### 4.5 节假日

- `GET /api/holidays?year=`
- `POST /api/holidays/import` 批量导入

## 5. 前端交互

### 5.1 字典管理页（BOSS）

列表 + 树形（父子字典）+ 批量编辑。

### 5.2 参数管理页（BOSS）

分组展示、说明文字、支持 JSON 编辑器。

### 5.3 审计日志页（BOSS）

高级筛选、字段级 diff 显示。

### 5.4 通知中心

顶部铃铛 + 下拉列表 + 全部通知页。

## 6. 边界与异常

1. **字典删除**：is_system=1 不可删；被其他表引用的不可删（查引用再决定）
2. **审计日志性能**：写入量大，写入层用异步队列
3. **参数热更失败**：变更事件失败不影响主流程，下次 TTL 刷新会拿到
4. **通知风暴**：同类通知短时间合并（如 10 分钟内多个 SLA 预警合并为一条摘要）

## 7. AI 集成点

无直接 AI，但：

- 审计日志供 NL2SQL Agent 查询
- 通知模板内容允许 AI 生成（如催款话术）

## 8. 测试要点

- 字典级联（如客户级别 → 行业）
- 参数变更的影响范围
- 审计写入不阻塞主业务
- 通知去重/合并
- 节假日对 SLA 计算的影响

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
