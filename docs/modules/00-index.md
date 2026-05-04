# RMSV2 模块详细规格 · 索引

本目录是系统各模块的**开发级规格文档**，面向自动化代码生成与人工开发对齐意图。阅读顺序：

| # | 模块 | 关键词 |
| --- | --- | --- |
| 01 | [认证与权限](01-auth-permission.md) | 登录/RBAC/三角色 |
| 02 | [客户与站点](02-customer.md) | 客户/联系人/站点 |
| 03 | [仪器与型号主数据](03-instrument.md) | 仪器档案/二维码/型号知识 |
| 04 | [合同管理](04-contract.md) | AMC/维修/搬迁三类合同参数化 |
| 05 | [服务计划引擎](05-service-plan.md) | 巡检/PM 自动铺排 |
| 06 | [服务任务](06-service-task.md) | 核心工单状态机 |
| 07 | [工程师与派工](07-engineer-dispatch.md) | 工时/外协/智能派工 |
| 08 | [成本管理](08-cost-management.md) | 工时×配件×差旅归集 |
| 09 | [库存管理](09-inventory.md) | 配件/耗材/出入库 |
| 10 | [采购申请](10-procurement.md) | 链接式粘贴/三级审批 |
| 11 | [财务](11-finance.md) | 开票/回款/应收 |
| 12 | [报告生成](12-report.md) | 任务级/周期级自动 PDF |
| 13 | [知识库](13-knowledge-base.md) | 手册/案例/专家/RAG |
| 14 | [AI 网关与 Agent](14-ai-agents.md) | 6 个 Agent 详解 |
| 15 | [系统管理](15-system-admin.md) | 审计/字典/参数 |

## 通用约定

**字段类型简写**：

- `PK`=主键 `FK`=外键 `UK`=唯一 `IDX`=索引
- `DT`=DATETIME `D`=DATE `S(n)`=VARCHAR(n) `T`=TEXT `LT`=LONGTEXT
- `BI`=BIGINT `I`=INT `TI`=TINYINT `DEC(p,s)`=DECIMAL

**状态约定**：

- 所有状态字段存 `VARCHAR(20)`，使用英文枚举常量（如 `PENDING`）
- 状态机用 Mermaid 或文字状态转移表描述

**API 约定**：

- REST 风格 `/api/{resource}/...`
- 响应统一格式 `{ code: 0, data: ..., msg: "" }`
- 错误码非零，`msg` 必填
- 鉴权通过 JWT `Authorization: Bearer <token>`
- 分页参数 `?page=1&size=20`，返回 `{ total, list }`

**时间约定**：

- 所有时间戳 UTC+8，DB 存 `DATETIME`，前后端用 ISO 8601 字符串 `2026-04-17T10:30:00+08:00`
- 业务日期用 `DATE`，如合同起止、计划日期

**权限约定**：三角色 `BOSS` / `STAFF` / `ENGINEER`，另有 `CUSTOMER`（小程序端）。

**数据隔离**：

- ENGINEER 只能访问自己 `primary_engineer_id = me OR task_engineer.engineer_id = me` 的任务数据
- 外协 ENGINEER 额外限制见各模块
- CUSTOMER 只能访问自己所属 customer_id 下的数据

## 文档维护规则

1. 新增字段/状态/规则，必须同步更新本目录下对应模块文件
2. 字段变更要在文件末尾的"变更记录"追加条目
3. Prototype 原型的 UI 与模块文档不一致时，以模块文档为准
4. AI 集成点的 prompt 模板统一维护在 `14-ai-agents.md`
