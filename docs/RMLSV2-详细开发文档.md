# RMSV2 详细开发文档（基于代码分析）

> 本文档基于 2026-05-08 对全部源码的静态分析自动生成，覆盖后端、前端、AI 服务三个子系统的完整架构、API、数据模型和业务逻辑。

---

## 目录

- [1. 项目总览](#1-项目总览)
- [2. 技术栈与依赖](#2-技术栈与依赖)
- [3. 项目结构](#3-项目结构)
- [4. 后端架构（Java / Spring Boot）](#4-后端架构)
  - [4.1 包结构与分层](#41-包结构与分层)
  - [4.2 公共模块 common](#42-公共模块-common)
  - [4.3 认证与权限 auth](#43-认证与权限-auth)
  - [4.4 客户域 customer](#44-客户域-customer)
  - [4.5 仪器域 instrument](#45-仪器域-instrument)
  - [4.6 合同域 contract](#46-合同域-contract)
  - [4.7 服务任务域 task](#47-服务任务域-task)
  - [4.8 工程师域 engineer](#48-工程师域-engineer)
  - [4.9 服务计划域 plan](#49-服务计划域-plan)
  - [4.10 库存域 inventory](#410-库存域-inventory)
  - [4.11 采购域 procurement](#411-采购域-procurement)
  - [4.12 成本域 cost](#412-成本域-cost)
  - [4.13 财务域 finance](#413-财务域-finance)
  - [4.14 报告域 report](#414-报告域-report)
  - [4.15 知识库域 knowledge](#415-知识库域-knowledge)
  - [4.16 系统管理域 admin](#416-系统管理域-admin)
  - [4.17 AI 网关域 ai](#417-ai-网关域-ai)
  - [4.18 维保客户聚合 amc](#418-维保客户聚合-amc)
  - [4.19 覆盖判定域 coverage](#419-覆盖判定域-coverage)
  - [4.20 天眼查域 external](#420-天眼查域-external)
  - [4.21 统计域 stats](#421-统计域-stats)
  - [4.22 员工管理域 employees](#422-员工管理域-employees)
- [5. 前端架构（Vue 3 / Vite）](#5-前端架构)
  - [5.1 路由结构](#51-路由结构)
  - [5.2 状态管理](#52-状态管理)
  - [5.3 API 层](#53-api-层)
  - [5.4 页面清单与功能](#54-页面清单与功能)
  - [5.5 设计令牌与 UI 规范](#55-设计令牌与-ui-规范)
  - [5.6 认证流程](#56-认证流程)
  - [5.7 角色菜单矩阵](#57-角色菜单矩阵)
- [6. AI 服务架构（Python / FastAPI）](#6-ai-服务架构)
  - [6.1 端点一览](#61-端点一览)
  - [6.2 LLM 客户端](#62-llm-客户端)
  - [6.3 Agent 设计](#63-agent-设计)
  - [6.4 配置管理](#64-配置管理)
- [7. 数据库设计](#7-数据库设计)
  - [7.1 表清单（30+ 表）](#71-表清单)
  - [7.2 Flyway 迁移脚本](#72-flyway-迁移脚本)
  - [7.3 种子数据](#73-种子数据)
- [8. 状态机](#8-状态机)
  - [8.1 服务任务状态机（9 态）](#81-服务任务状态机)
  - [8.2 合同状态机](#82-合同状态机)
  - [8.3 采购状态机](#83-采购状态机)
  - [8.4 服务计划状态机](#84-服务计划状态机)
- [9. 安全模型](#9-安全模型)
- [10. 部署架构](#10-部署架构)
- [11. 开发指南](#11-开发指南)
- [12. 已实现 vs 待实现](#12-已实现-vs-待实现)

---

## 1. 项目总览

**RMSV2**（仪器维修服务管理系统）是一个面向政府客户（质检、疾控、农科、医院、计量等）的 AI 赋能维修服务平台。

### 三条业务线

| 业务线 | 计费模式 | 核心流程 |
|--------|----------|----------|
| AMC 包年维保 | 年度预付 | 合同 → 仪器绑定 → 巡检/PM 计划 → 自动派工 → 维修免费 → 年度报告 |
| 按次维修 | 单次报价 | 报修 → 报价审批 → 执行 → 验收 → 结算 |
| 搬迁 | 项目制 | 勘测 → 方案 → 拆卸 → 运输 → 安装 → 调试 → 验收 |

### 角色模型

| 角色 | 标识 | 权限范围 |
|------|------|----------|
| 老板 BOSS | `ROLE_BOSS` | 全权限：审批、员工管理、财务、系统配置 |
| 后勤 STAFF | `ROLE_STAFF` | 客户/合同/任务/库存/采购等运营操作 |
| 工程师 ENGINEER | `ROLE_ENGINEER` | 仅查看和操作自己被分配的任务，不可见合同金额 |
| 客户 CUSTOMER | `ROLE_CUSTOMER` | 小程序端身份，不用于内部 API |

---

## 2. 技术栈与依赖

### 后端（backend/）

| 类别 | 技术 | 版本 |
|------|------|------|
| 语言 | Java | 21 |
| 框架 | Spring Boot | 3.3.5 |
| ORM | MyBatis-Plus | 3.5.7 |
| 数据库迁移 | Flyway | — |
| 开发/测试数据库 | H2 (MODE=MySQL) | — |
| 生产数据库 | MySQL | 8.0 |
| 认证 | JWT (jjwt) | 0.12.5 |
| 密码加密 | Spring Security Crypto (BCrypt) | — |
| Excel | Apache POI | 5.2.5 |
| 构建 | Maven Wrapper | — |

**pom.xml 核心依赖**：
- `spring-boot-starter-web` / `spring-boot-starter-validation` / `spring-boot-starter-jdbc` / `spring-boot-starter-test`
- `mybatis-plus-spring-boot3-starter`
- `h2` (runtime) / `mysql-connector-j` (runtime)
- `flyway-core` + `flyway-mysql`
- `spring-security-crypto`
- `jjwt-api` / `jjwt-impl` / `jjwt-jackson`
- `poi-ooxml`
- `lombok`

### 前端（admin-web/）

| 类别 | 技术 | 版本 |
|------|------|------|
| 框架 | Vue | 3.5.13 |
| 构建 | Vite | 5.4.10 |
| UI 库 | Element Plus | 2.8.7 |
| 状态 | Pinia | 2.2.6 |
| 路由 | Vue Router | 4.4.5 |
| HTTP | Axios | 1.7.7 |
| 图表 | ECharts + vue-echarts | 6.0.0 / 8.0.1 |
| 二维码 | qrcode | 1.5.4 |
| 测试 | Vitest + @vue/test-utils | 2.1.4 |

### AI 服务（ai-service/）

| 类别 | 技术 | 版本 |
|------|------|------|
| 语言 | Python | 3.13 |
| 框架 | FastAPI | 0.115.5 |
| 服务器 | Uvicorn | 0.32.1 |
| HTTP | httpx | 0.27.2 |
| 数据验证 | Pydantic | 2.9.2 |
| 配置 | python-dotenv | 1.0.1 |
| 测试 | pytest + pytest-asyncio | 8.3.3 / 0.24.0 |

### 移动端（mobile/）

| 类别 | 技术 | 版本 |
|------|------|------|
| 框架 | uni-app (dcloudio) | 3.0.0 |
| 状态 | Pinia | 3.0.4 |
| 国际化 | vue-i18n | 9.1.9 |

---

## 3. 项目结构

```
RMLSV2/
├── backend/                          # Java 21 / Spring Boot 3 后端
│   ├── src/main/java/com/rms/
│   │   ├── RmsApplication.java       # 入口，@MapperScan("com.rms.**.mapper")
│   │   ├── common/                   # R<T>, PageResult<T>, BizException, GlobalExceptionHandler, MybatisPlusConfig
│   │   ├── auth/                     # JWT, JwtFilter, RoleCheckInterceptor, @RequireRole, AuthContext
│   │   ├── customer/                 # Customer + Site + Contact
│   │   ├── instrument/               # Instrument + InstrumentModel + Excel导入导出
│   │   ├── contract/                 # Contract + ContractInstrument + ContractSLA + Template + Word生成
│   │   ├── task/                     # ServiceTask + TaskEngineer（9态状态机）
│   │   ├── engineer/                 # Engineer 主数据
│   │   ├── plan/                     # ServicePlan 巡检/PM 计划
│   │   ├── inventory/                # Parts + Inventory + InventoryFlow
│   │   ├── procurement/              # PurchaseRequest 3级审批 + 快递100
│   │   ├── cost/                     # Timesheet + Expense + PartsUsage + CostSummary
│   │   ├── finance/                  # Invoice + Payment + 应收聚合
│   │   ├── report/                   # TaskReport AI生成报告
│   │   ├── knowledge/                # KnowledgeDoc 知识库
│   │   ├── admin/                    # DictItem + SysParam + AuditLog + Notification
│   │   ├── ai/                       # AiGatewayClient + AiController（转发到ai-service）
│   │   ├── amc/                      # AmcCustomerController 维保客户聚合
│   │   ├── coverage/                 # CoverageService 覆盖判定（AMC/质保/无）
│   │   ├── external/                 # EnterpriseController 天眼查集成
│   │   ├── stats/                    # StatsController 统计看板
│   │   └── employee/                 # EmployeeService 员工管理
│   ├── src/main/resources/
│   │   ├── application.yml           # 主配置
│   │   ├── application-dev.yml       # 开发配置（H2）
│   │   ├── application-prod.yml      # 生产配置（MySQL + 环境变量）
│   │   └── db/migration/             # Flyway 脚本 V1~V18
│   ├── src/test/java/com/rms/        # 7 个集成测试类，55+ @Test 方法
│   ├── pom.xml
│   └── Dockerfile
│
├── admin-web/                        # Vue 3 / Vite / Element Plus 管理台
│   ├── src/
│   │   ├── main.js                   # 入口：Pinia + Router + Element Plus + 29个图标全局注册
│   │   ├── App.vue                   # 全局布局 + 设计令牌 + 暗色主题
│   │   ├── router/index.js           # 23条路由，Hash模式
│   │   ├── api/http.js               # 唯一 Axios 实例，自动解包 res.data.data
│   │   ├── stores/auth.js            # 唯一 Pinia Store（JWT + 用户信息）
│   │   ├── constants/status.js       # 枚举 → 中文标签 + 标签颜色映射
│   │   ├── views/                    # 23 个 Vue 视图
│   │   └── __tests__/                # 1 个测试文件
│   ├── vite.config.js                # 代理 /api → :8080，Element Plus 自动导入
│   └── package.json
│
├── ai-service/                       # Python / FastAPI AI 微服务
│   ├── app/
│   │   ├── main.py                   # FastAPI 应用，4个端点
│   │   ├── config.py                 # Settings（LLM_PROVIDER/BASE_URL/KEY/MODEL）
│   │   ├── llm.py                    # LlmClient（OpenAI兼容，重试，JSON解析）
│   │   └── agents/
│   │       ├── intake.py             # 报修录入 Agent
│   │       └── diagnosis.py          # 故障诊断 Agent
│   ├── tests/                        # 3个测试文件（配置 + Live LLM）
│   ├── requirements.txt
│   ├── pytest.ini
│   └── .env.example
│
├── mobile/                           # uni-app 小程序/移动端
├── deploy/                           # Docker Compose + nginx + 部署脚本
│   ├── docker-compose.yml
│   ├── nginx.conf
│   └── sync-to-cmuzi.sh
├── docs/                             # 设计文档 + 15个模块规格
│   ├── RMSV2-开发文档.md
│   └── modules/00-index.md ~ 15-system-admin.md
├── prototype/                        # 交互式 HTML 原型
└── DEV_STATUS.md                     # 开发进度快照
```

---

## 4. 后端架构

### 4.1 包结构与分层

每个业务域遵循统一的分层模式：

```
com.rms.{domain}/
├── controller/    # REST 端点，@RestController + @RequestMapping
├── service/       # 业务逻辑，事务管理
├── mapper/        # MyBatis-Plus Mapper 接口
├── entity/        # 数据库实体（@TableName, @TableId）
└── dto/           # 请求/响应数据传输对象（record 或内部类）
```

**MyBatis-Plus 配置**：
- `@MapperScan("com.rms.**.mapper")` 自动扫描所有 Mapper
- `map-underscore-to-camel-case: true` 自动驼峰映射
- `PaginationInnerInterceptor` 分页插件已注册
- 无全局逻辑删除配置（避免 status 字段误判）

**响应统一包装**：
```java
// com.rms.common.R<T>
{ "code": 0, "msg": "ok", "data": <T> }
// 失败时
{ "code": 非0, "msg": "错误信息", "data": null }
```

**分页统一格式**：
```java
// com.rms.common.PageResult<T>
{ "total": 100, "list": [...] }
// 请求参数：?page=1&size=20（默认）
```

**异常处理**：
- `BizException.of(code, msg)` 抛出业务异常
- `GlobalExceptionHandler` 捕获并转为 `R.fail`，HTTP 状态码始终 200

### 4.2 公共模块 common

| 类 | 用途 |
|---|---|
| `R<T>` | 统一响应包装，`R.ok(data)` / `R.fail(code, msg)` |
| `PageResult<T>` | 分页响应，包含 `total` 和 `list` |
| `BizException` | 业务异常，携带错误码和消息 |
| `GlobalExceptionHandler` | `@RestControllerAdvice`，捕获 `BizException` 和 `MethodArgumentNotValidException` |
| `MybatisPlusConfig` | 注册 `PaginationInnerInterceptor` 分页插件 |

### 4.3 认证与权限 auth

#### 核心组件

| 组件 | 类型 | 职责 |
|------|------|------|
| `AuthService` | Service | 登录验证（BCrypt）、修改密码 |
| `JwtService` | Service | JWT 签发和验证（HMAC-SHA, HS256） |
| `JwtFilter` | Filter | `OncePerRequestFilter`，拦截所有请求提取 Bearer token |
| `RoleCheckInterceptor` | Interceptor | `HandlerInterceptor`，读取 `@RequireRole` 注解校验角色 |
| `AuthContext` | 工具类 | `currentUser()` 从 request attribute 获取 `UserPrincipal` |
| `@RequireRole` | 注解 | 标记在 Controller 方法/类上，声明所需角色 |

#### JWT 流程

1. **登录**：`POST /api/auth/login` → BCrypt 验证 → 签发 JWT（含 id/username/realName/roles claims）→ 返回 token
2. **请求拦截**：`JwtFilter` 提取 `Authorization: Bearer <token>` → 解析 → 存入 request attribute
3. **角色检查**：`RoleCheckInterceptor` 读取 `@RequireRole` → 检查用户是否拥有任一所需角色
4. **获取当前用户**：`AuthContext.currentUser()` 返回 `UserPrincipal(id, username, realName, roles)`

#### 安全配置

- 白名单：`/auth/login`, `/h2-console/**`
- 可通过 `app.auth.enabled=false` 禁用（测试用）
- 密码：BCrypt，最少 6 字符
- Token TTL：可配置（默认 24h）

#### UserPrincipal（record）

```java
public record UserPrincipal(Long id, String username, String realName, List<String> roles) {}
```

### 4.4 客户域 customer

#### 数据库表

**customer**（客户主表）：
- `id`, `name`, `short_name`, `credit_code`（18位统一社会信用代码，唯一）
- `customer_level`（省级/市级/区级/镇级）, `industry`（质检/疾控/计量/农科/医院/高校/其他）
- `region`（GB/T 2260 行政区划码）, `region_name`, `address`
- 发票信息：`invoice_title`, `invoice_tax_no`, `invoice_bank`, `invoice_account`, `invoice_phone`, `invoice_address`
- `first_service_year`, `total_contract_amount`, `remark`, `status`, `created_by`, `created_at`, `updated_at`

**customer_contact**（联系人）：
- `id`, `customer_id`（FK）, `name`, `position`, `phone`, `phone2`, `email`
- `wx_openid`（微信小程序绑定）, `is_primary`（每个客户唯一主联系人）, `can_approve`, `sort`, `status`

**customer_site**（站点/地址）：
- `id`, `customer_id`（FK）, `name`, `code`, `address`
- `lng`, `lat`（DECIMAL 10,6，GPS坐标）, `contact_id`（FK）, `access_note`, `floor`, `status`

#### API 端点

| 方法 | 路径 | 角色 | 说明 |
|------|------|------|------|
| GET | `/customers` | ALL | 分页列表，支持 keyword/region/industry 过滤，返回包含仪器数、在保数、维修质保数、逾期数、活跃合同数 |
| GET | `/customers/{id}` | ALL | 客户详情 |
| POST | `/customers` | BOSS/STAFF | 创建客户 |
| PUT | `/customers/{id}` | BOSS/STAFF | 更新客户 |
| POST | `/customers/{id}/archive` | BOSS/STAFF | 归档（软删除，status=0） |
| GET | `/customers/{id}/instruments` | ALL | 该客户的仪器列表（含覆盖状态：AMC/质保/待激活） |
| GET | `/customers/{id}/contracts` | ALL | 该客户的合同列表（工程师不可见金额/付款条款） |
| GET | `/customers/{id}/sites` | ALL | 该客户的站点列表 |
| POST | `/customers/{id}/sites` | BOSS/STAFF | 创建站点 |
| PUT | `/customers/{id}/sites/{siteId}` | BOSS/STAFF | 更新站点 |
| DELETE | `/customers/{id}/sites/{siteId}` | BOSS/STAFF | 删除站点（有仪器时禁止删除） |

#### 业务规则

- 列表返回 `CustomerListItemVO`，包含 5 个聚合指标：`instrumentCount`, `inWarrantyCount`, `repairWarrantyCount`, `overdueCount`, `activeContractCount`
- 创建时写入企业缓存
- 软删除（status=0）

### 4.5 仪器域 instrument

#### 数据库表

**instrument_model**（型号主数据）：
- `id`, `brand`, `model`（联合唯一）, `category`, `display_name`
- `recommended_inspection_freq`, `recommended_pm_freq`
- `typical_fault_tags`（JSON）, `avg_repair_hours`, `avg_repair_cost`

**instrument**（仪器档案）：
- `id`, `qr_code`（唯一，格式 `RMS-{8位HEX}`）, `customer_id`, `site_id`
- `brand`, `model`, `model_master_id`（FK→instrument_model）, `serial_no`, `category`, `asset_no`
- `instrument_name`, `accessories`, `service_scope`, `exclude_consumables`（V17新增）
- `manufacture_date`, `purchase_date`, `warranty_status`
- `current_contract_id`, `health_score`（0-100）, `total_repairs`, `total_inspections`, `total_pms`
- `qr_printed`, `status`, `remark`, `created_by`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/instruments` | 分页列表，keyword/brand/category/customer/site 过滤 |
| GET | `/instruments/{id}` | 仪器详情 |
| GET | `/instruments/by-qr/{qrCode}` | QR码查询 |
| POST | `/instruments` | 创建（自动生成QR码，初始 healthScore=100） |
| PUT | `/instruments/{id}` | 更新 |
| DELETE | `/instruments/{id}` | 软删除 |
| POST | `/instruments/{id}/mark-qr-printed` | 标记QR已打印 |
| POST | `/instruments/batch-mark-qr-printed` | 批量标记 |
| GET | `/instruments/export` | 导出 Excel（23列） |
| GET | `/instruments/import-template` | 下载导入模板 |
| POST | `/instruments/import` | Excel 导入（校验同客户下 serial_no/asset_no 重复） |

#### 关键逻辑

- QR 码创建后不可变，格式 `RMS-{8位HEX}`
- Excel 导出：23 列，冻结首行，自动筛选
- Excel 导入：校验表头 → 解析客户/站点名称 → 检查重复 → 逐行报错
- 列表返回 `InstrumentListVO`，通过批量加载 enrich 客户名/站点名

### 4.6 合同域 contract

#### 数据库表

**contract**：
- `id`, `contract_no`（唯一，格式 `HT{yyMM}-{4位序号}`）
- `customer_id`, `contract_type`（AMC/REPAIR/RELOCATION）
- `template_id`（FK→contract_template）, `start_date`, `end_date`（非AMC可为null）
- `amount`, `payment_terms`, `status`（DRAFT/PENDING_APPROVAL/ACTIVE/TERMINATED）
- `report_cycle`, `warranty_months`（维修质保月数）
- `signed_date`, `signed_file_url`, `remark`, `created_by`, `approved_by`, `approved_at`

**contract_instrument**（合同覆盖仪器）：
- `id`, `contract_id`, `instrument_id`（联合唯一）
- `instrument_name`, `brand`, `model`, `serial_no`（冗余存储）
- `inspection_freq`, `inspection_req`, `inspection_2_freq`, `inspection_2_req`
- `pm_freq`, `pm_req`
- `parts_policy`（FULL/LIMIT/EXCLUDE/CONSUMABLE_ONLY）, `parts_limit_amount`, `remark`

**contract_sla**（SLA 等级）：
- `id`, `contract_id`, `priority`（NORMAL/URGENT/CRITICAL）
- `response_hours`, `arrive_hours`, `fix_hours`, `penalty_rule`

**contract_template**（合同模板）：
- `id`, `name`, `contract_type`, `description`, `payment_terms_default`, `service_scope`
- `is_builtin`, `status`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/contracts` | 分页列表，type/status/customer/keyword 过滤 |
| GET | `/contracts/{id}` | 详情（工程师不可见金额/付款条款/签字文件URL） |
| POST | `/contracts` | 创建（AMC 校验日期，REPAIR 校验 warrantyMonths） |
| PUT | `/contracts/{id}` | 更新（ACTIVE 状态只允许修改软字段） |
| POST | `/contracts/{id}/approve` | 审批：DRAFT/PENDING_APPROVAL → ACTIVE，AMC 自动生成服务计划 |
| POST | `/contracts/{id}/reject` | 驳回：回到 DRAFT |
| POST | `/contracts/{id}/terminate` | 终止 ACTIVE 合同 |
| GET | `/contracts/{id}/instruments` | 合同覆盖仪器列表（含服务条款） |
| POST | `/contracts/{id}/instruments` | 添加仪器 |
| POST | `/contracts/{id}/instruments/batch` | 批量添加仪器 |
| PUT | `/contracts/{id}/instruments/{ciId}` | 更新覆盖条款 |
| DELETE | `/contracts/{id}/instruments/{ciId}` | 移除仪器 |
| POST | `/contracts/{id}/upload-signed` | 上传签字 PDF |
| GET | `/contracts/{id}/signed-file/{filename}` | 下载签字文件 |
| POST | `/contracts/draft-docx` | 从请求体生成 Word 初稿 |
| GET | `/contracts/{id}/draft-docx` | 从数据库生成 Word 初稿 |

#### 关键逻辑

- 合同编号 `HT{yyMM}-{4位序号}` 在 DRAFT 阶段生成，永不复用
- AMC 审批通过后自动生成服务计划（巡检/PM 按合同周期均匀分布）
- Word 初稿使用 Apache POI 直接生成（无模板文件），包含：标题、甲乙方、合同条款、服务范围、付款条款、违约/争议、签章
- 金额大写转换（中文大写）

### 4.7 服务任务域 task

#### 数据库表

**service_task**：
- `id`, `task_no`（唯一，格式 `T-{yyMM}-{4位序号}`）
- `task_type`（REPAIR/INSPECTION/PM/RELOCATION）, `source`（QR/CUSTOMER/STAFF/PLAN/AI）
- `contract_id`, `customer_id`, `site_id`, `instrument_id`
- `fault_desc`, `priority`, `is_free`
- SLA 截止时间：`sla_arrive_deadline`, `sla_fix_deadline`
- `expected_arrive_at`, `status`
- `primary_engineer_id`（主工程师）
- 时间戳：`arrived_at`, `finished_at`, `closed_at`
- `total_cost`, `rating`
- `ai_intake_raw`, `ai_diagnosis_raw`, `remark`, `created_by`

**task_engineer**（任务-工程师多对多）：
- `id`, `task_id`, `engineer_id`（联合唯一）, `role`（LEAD）, `joined_at`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/tasks` | 分页列表，status/type/keyword/customer/engineer 过滤（工程师只看自己的） |
| GET | `/tasks/kanban` | 看板：按状态分组，每列最多50条 |
| GET | `/tasks/{id}` | 详情 |
| POST | `/tasks` | 创建（自动生成 taskNo，根据 priority 设置 SLA） |
| PUT | `/tasks/{id}` | 编辑（仅 NEW/DISPATCHED 状态，工程师只能编辑自己创建的） |
| POST | `/tasks/{id}/dispatch` | 派工：NEW → DISPATCHED |
| POST | `/tasks/{id}/transition` | 状态流转：`{ toStatus }` |
| POST | `/tasks/{id}/attachments` | 上传照片/签名 |
| GET | `/tasks/{id}/files/{filename}` | 下载附件 |

#### 状态机（详见第 8 节）

```
NEW → DISPATCHED → ONSITE → DIAGNOSED → REPAIRING → DONE → VERIFIED → CLOSED
                                                                    ↑
                                                          CANCELLED（侧出口）
```

#### 关键逻辑

- taskNo 格式 `T-{yyMM}-{4位序号}`，自动生成
- SLA 自动设置：URGENT=4h, CRITICAL=2h, NORMAL=24h
- `is_free` 在创建时根据是否有合同自动设置
- 工程师数据隔离：`primary_engineer_id = me OR task_engineer.engineer_id = me`
- 状态流转仅允许单步前进，不允许跳级或回退

### 4.8 工程师域 engineer

#### 数据库表

**engineer**：
- `id`, `user_id`（FK→sys_user，唯一）, `employee_no`
- `is_outsourced`, `outsource_company`
- `region`, `skills`（JSON数组）, `level`（SENIOR/EXPERT）
- `status`（AVAILABLE）, `hourly_rate`, `avatar_color`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/engineers` | 列表（可按 status 过滤） |

#### 关键逻辑

- 外包工程师通过 `is_outsourced=true` 标识，不是独立角色
- 外包工程师不可见合同金额
- `hourly_rate` 用于成本计算

### 4.9 服务计划域 plan

#### 数据库表

**service_plan**：
- `id`, `contract_id`, `instrument_id`
- `plan_type`（INSPECTION/PM）, `sequence_in_year`, `planned_date`
- `status`（PENDING）, `task_id`（关联生成的任务）
- `scheduled_engineer_id`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/service-plans` | 列表，date range + status 过滤，enrich 合同/客户/仪器/工程师名称 |

#### 关键逻辑

- AMC 合同审批通过时自动生成全年计划
- 巡检均匀分布（避开前7天和后14天）
- PM 放在周期 40% 之后，避开巡检日期 ±3 天
- 跳过周末和节假日

### 4.10 库存域 inventory

#### 数据库表

**parts**（配件目录）：
- `id`, `sku`（唯一，格式 `P-{category}-{seq}`）, `name`, `brand`
- `category`, `spec`, `unit`, `safety_stock`, `avg_price`（加权平均）, `remark`, `status`

**inventory**（库存水平）：
- `id`, `item_type`, `item_id`, `warehouse`, `qty`, `avg_cost`, `updated_at`

**inventory_flow**（库存流水）：
- `id`, `item_type`, `item_id`, `flow_type`（IN/OUT）, `qty`, `unit_price`, `total_amount`
- `warehouse`, `ref_type`, `purchase_request_id`, `task_id`, `cost_owner`, `operator_id`, `operator_name`, `remark`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/inventory/parts` | 分页配件列表（含库存量，支持低于安全库存过滤） |
| GET | `/inventory/flows` | 分页库存流水 |
| POST | `/inventory/in` | 入库（更新加权平均成本） |
| POST | `/inventory/out` | 出库（扣减库存） |
| GET | `/inventory/stats` | 零件数 + 库存总价值 |

#### 关键逻辑

- 入库时重新计算加权平均成本
- 出库使用当前 avg_cost
- 零件领用一步完成：写 parts_usage → 写 inventory_flow(OUT) → 扣减 inventory → 重算成本

### 4.11 采购域 procurement

#### 数据库表

**purchase_request**：
- `id`, `request_no`（唯一，格式 `PR-{yyMM}-{序号}`）
- `applicant_id`, `applicant_name`, `task_id`, `req_type`, `priority`
- `reason`, `total_estimated`, `total_actual`
- `status`（PENDING_REVIEW/PENDING_APPROVAL/APPROVED/REJECTED/PURCHASING/STOCKED）
- 审批信息：`review_comment`, `approve_comment`, `reject_reason`, `reviewed_by/at`, `approved_by/at`, `rejected_by/at`
- 采购信息：`purchased_by/at`, `arrived_at`, `stocked_at`
- 物流信息：`courier_company`, `tracking_no`, `receiver_phone`, `shipped_at`

**purchase_request_item**：
- `id`, `request_id`, `sort_no`, `name`, `spec`, `qty`, `unit`
- `est_unit_price`, `actual_unit_price`
- `source_platform`（TAOBAO/XIANYU/JD/PDD/OFFLINE）, `source_url`, `source_title`, `source_price`
- `seller_name`, `seller_rating`, `photo_urls`（JSON）
- `parts_id`, `received_qty`

**purchase_request_approval**：
- `id`, `request_id`, `actor_id`, `actor_name`, `actor_role`, `action`, `comment`, `acted_at`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/purchase-requests` | 分页列表，status/priority/keyword 过滤 |
| GET | `/purchase-requests/{id}` | 详情（请求 + 明细 + 审批记录） |
| POST | `/purchase-requests` | 创建采购申请（含明细行） |
| POST | `/purchase-requests/{id}/review` | 审核：PENDING_REVIEW → PENDING_APPROVAL（BOSS） |
| POST | `/purchase-requests/{id}/approve` | 审批：PENDING_APPROVAL → APPROVED（BOSS） |
| POST | `/purchase-requests/{id}/reject` | 驳回 → REJECTED（BOSS） |
| POST | `/purchase-requests/{id}/start-purchase` | 开始采购：APPROVED → PURCHASING |
| GET | `/purchase-requests/{id}/progress` | 查询物流（快递100集成） |
| POST | `/purchase-requests/{id}/tracking` | 录入快递单号 |
| POST | `/purchase-requests/{id}/stock` | 标记入库：PURCHASING → STOCKED |

#### 关键逻辑

- 5态流水线：PENDING_REVIEW → PENDING_APPROVAL → APPROVED → PURCHASING → STOCKED
- 快递100集成（支持顺丰，需手机号验证）
- 审批记录 `purchase_request_approval` 完整审计

### 4.12 成本域 cost

#### 数据库表

**task_timesheet**（工时记录）：
- `id`, `task_id`, `engineer_id`
- `event_type`（DEPART/ARRIVE/START_WORK/PAUSE/RESUME/LEAVE/RETURN）
- `event_time`, `lng`, `lat`, `source`（APP/MANUAL）, `note`

**task_expense**（费用）：
- `id`, `task_id`, `engineer_id`, `engineer_name`
- `expense_type`（TRANSPORT/FUEL/TOLL/PARKING/MEAL/LODGING/OTHER）
- `amount`, `occurred_on`, `invoice_url`
- `approval_status`, `approver_id`, `approved_at`, `reject_reason`, `remark`

**task_parts_usage**（配件消耗）：
- `id`, `task_id`, `parts_id`, `parts_name`, `qty`, `unit_cost`, `total_cost`
- `cost_owner`（CONTRACT/CUSTOMER）, `remark`, `used_at`

**task_cost_summary**（成本汇总）：
- `task_id`（PK）, `labor_cost`, `parts_cost_bear`, `parts_cost_billable`
- `expense_cost`, `total_cost`, `revenue`, `gross_profit`
- `total_hours`, `engineer_count`, `updated_at`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/cost/task/{taskId}` | 完整成本视图：汇总 + 工时 + 费用 + 配件 |
| POST | `/cost/task/{taskId}/timesheet` | 添加工时事件，触发重算 |
| GET | `/cost/expense/pending` | 待审批费用列表 |
| POST | `/cost/expense/{id}/approve` | 审批费用（原子检查） |
| POST | `/cost/expense/{id}/reject` | 驳回费用 |
| POST | `/cost/task/{taskId}/expense` | 添加费用（<=50元自动审批） |
| POST | `/cost/task/{taskId}/parts-usage` | 消耗配件（库存扣减 + 流水 + 重算） |
| POST | `/cost/task/{taskId}/recompute` | 手动重算成本 |

#### 关键逻辑

- 费用审批阈值：<=50 元自动审批
- 配件领用一步完成：写 parts_usage → 写 inventory_flow(OUT) → 扣减 inventory → 重算 cost_summary
- 成本重算：工时（hours × hourly_rate）+ 配件（CONTRACT/CUSTOMER 分摊）+ 已审批费用

### 4.13 财务域 finance

#### 数据库表

**invoice**（发票）：
- `id`, `invoice_no`, `customer_id`, `customer_name`, `contract_id`, `task_id`
- `invoice_type`, `amount`, `tax_rate`, `tax_amount`, `total_amount`
- `items`（JSON text）, `status`（DRAFT/ISSUED）, `issued_date`, `file_url`, `remark`

**payment**（回款）：
- `id`, `customer_id`, `customer_name`, `contract_id`, `invoice_id`
- `amount`, `paid_date`, `method`, `voucher_no`, `voucher_url`, `remark`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/finance/invoices` | 分页发票列表 |
| POST | `/finance/invoices` | 创建发票（自动计算税额） |
| POST | `/finance/invoices/{id}/issue` | 开票：DRAFT → ISSUED |
| GET | `/finance/payments` | 分页回款列表 |
| POST | `/finance/payments` | 录入回款 |
| GET | `/finance/receivables` | 应收聚合：每客户的已开票 vs 已收款 |

### 4.14 报告域 report

#### 数据库表

**task_report**：
- `id`, `task_id`, `report_type`, `title`, `content_md`, `pdf_url`
- `version`, `generated_at`, `sent_at`, `edited_at`, `tokens`, `latency_ms`

**periodic_report**：
- `id`, `contract_id`, `cycle_type`, `period_start`, `period_end`
- `title`, `content_md`, `pdf_url`, `status`, `generated_at`, `reviewed_at`, `sent_at`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/reports/task/{taskId}` | 任务报告列表 |
| POST | `/reports/task/{taskId}/generate` | AI 生成报告（调用 ai-service，失败回退模板） |

#### 关键逻辑

- 报告生成：组装任务上下文（故障、成本、配件）→ 调用 AI → 生成 Markdown → 版本管理
- AI 不可用时回退到模板生成

### 4.15 知识库域 knowledge

#### 数据库表

**knowledge_doc**：
- `id`, `doc_type`（MANUAL/CASE/EXPERT/SOP）, `title`
- `brand`, `model`, `category`, `fault_tags`
- `content`, `summary`, `file_url`
- `source_task_id`, `source_engineer_name`
- `quality_score`, `is_featured`, `usage_count`
- `verified_by`, `verified_at`, `indexed`, `status`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/knowledge/docs` | 分页列表，docType/brand/keyword 过滤 |
| GET | `/knowledge/docs/{id}` | 详情（usage_count 自增） |
| POST | `/knowledge/docs` | 创建文档 |
| POST | `/knowledge/docs/{id}/feature` | 切换精选状态 |

### 4.16 系统管理域 admin

#### 数据库表

**dict_item**（数据字典）：
- `id`, `type_code`, `item_value`, `label`, `sort_no`, `is_default`, `status`

**sys_param**（系统参数）：
- `id`, `param_key`（唯一）, `param_value`, `value_type`, `description`

**audit_log**（审计日志）：
- `id`, `user_id`, `username`, `action`, `target_type`, `target_id`, `detail`, `ip`, `created_at`

**notification**（通知）：
- `id`, `user_id`, `category`, `title`, `content`, `payload`, `is_read`, `read_at`, `created_at`

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/admin/dict` | 字典项列表 |
| GET | `/admin/params` | 系统参数列表 |
| POST | `/admin/params/{key}` | 更新参数值 |
| GET | `/admin/audit` | 分页审计日志（BOSS only） |
| GET | `/admin/notifications` | 当前用户通知 |
| POST | `/admin/notifications/{id}/read` | 标记已读 |

### 4.17 AI 网关域 ai

#### 核心组件

**AiGatewayClient**：
- 基于 `RestTemplate` 的 HTTP 客户端，调用 ai-service
- 连接超时 5s，读取超时 90s
- 方法：`intake()`（解析故障文本）、`diagnose()`（故障诊断）、`health()`

**AiController**：
- `/ai/health`：AI 服务健康检查
- `/ai/intake/parse`：纯 AI 解析（仅预览）
- `/ai/intake/create-task`：完整流程：AI 解析 → 定位仪器 → 覆盖判定 → 创建免费任务（仅在有覆盖时）
- `/ai/diagnose`：AI 故障诊断

### 4.18 维保客户聚合 amc

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/amc-customers` | AMC 客户列表，含合同健康度、成本、预测 |
| GET | `/amc-customers/{customerId}` | 完整详情：仪器、任务、成本结构、逐仪器成本、月度趋势、工程师工时 |

#### 返回数据（AmcRow）

```java
customerId, customerName, regionName, industry,
contractId, contractNo, amount, endDate, daysLeft,
instrumentCount, inspPlan, inspDone, pmPlan, pmDone,
recentRepairs, costNow, costPct, forecastProfit, forecastPct, healthAvg
```

### 4.19 覆盖判定域 coverage

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/coverage/check?instrumentId=X` | 检查仪器覆盖状态 |

#### 三级覆盖判定

1. **AMC**：ACTIVE + 日期范围内 + 合同包含该仪器（通过 contract_instrument）
2. **WARRANTY**：最近一次 VERIFIED/CLOSED 任务的 finishedAt + contract.warranty_months（默认6）>= 今天
3. **NONE**：未覆盖

#### 返回结构

```java
CoverageResult {
  boolean covered;
  CoverageType type;  // AMC / WARRANTY / NONE
  Long contractId;
  String description;
}
```

### 4.20 天眼查域 external

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/external/enterprise/search?keyword=X` | 搜索天眼查（缓存优先，负缓存防浪费） |
| GET | `/external/enterprise/suggest?keyword=X` | 本地缓存模糊建议 |
| DELETE | `/external/enterprise/cache?keyword=X` | 清除缓存 |

#### 数据库表

**enterprise_cache**：
- `id`, `keyword`（唯一）, `name`, `credit_code`, `legal_person`, `reg_status`
- `reg_location`, `reg_capital`, `estiblish_time`, `city`, `district`, `district_code`
- `business_scope`, `industry`, `source`, `hit_count`

### 4.21 统计域 stats

#### API 端点

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/stats/me` | 个人看板：KPI、待办任务、最近完成 |
| GET | `/stats/dashboard` | 全局看板：KPI、合同分布、仪器健康度、月度趋势、即将到期合同、低健康仪器、未覆盖客户 |

### 4.22 员工管理域 employees

#### API 端点（全部 BOSS only）

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/employees/roles` | 内部角色列表 |
| GET | `/employees/stats` | 员工 KPI（总数/在职/停用/按角色） |
| GET | `/employees` | 分页列表，role/status 过滤 |
| GET | `/employees/{id}` | 详情 |
| POST | `/employees` | 创建（含角色分配） |
| PUT | `/employees/{id}` | 更新（含角色变更） |
| POST | `/employees/{id}/reset-password` | 管理员重置密码 |
| POST | `/employees/{id}/toggle-status` | 启用/停用（保护最后一个 BOSS） |

---

## 5. 前端架构

### 5.1 路由结构

| 路径 | 组件 | 权限 | 说明 |
|------|------|------|------|
| `/login` | Login.vue | 公开 | 登录页 |
| `/` | redirect | — | 重定向到 /dashboard |
| `/dashboard` | Dashboard.vue | 全部 | 客户管理主页（默认首页） |
| `/customers/:id` | CustomerDetail.vue | 全部 | 客户详情（合同/仪器/站点/任务） |
| `/data-board` | DataBoard.vue | BOSS/STAFF | 数据看板（ECharts图表） |
| `/my-tasks` | EngineerBoard.vue | 全部 | 角色自适应待办板 |
| `/instruments` | Instruments.vue | 全部 | 全局仪器列表 |
| `/instruments/:id` | InstrumentDetail.vue | 全部 | 仪器详情 + 维修历史 |
| `/contracts` | Contracts.vue | 全部 | 合同列表 |
| `/contracts/:id` | ContractDetail.vue | 全部 | 合同详情 + 仪器覆盖 + 附件 |
| `/tasks` | Tasks.vue | 全部 | 看板 + 新建报修 |
| `/tasks/:id` | TaskDetail.vue | 全部 | 任务详情 + 成本 + AI诊断 |
| `/calendar` | Calendar.vue | 全部 | 月度巡检/PM日历 |
| `/warehouse` | Warehouse.vue | 全部 | 配件库存 + 出入库 |
| `/procurement` | Procurement.vue | 全部 | 采购申请工作流 |
| `/finance` | Finance.vue | BOSS/STAFF | 发票/回款/应收 |
| `/knowledge` | Knowledge.vue | 全部 | 知识库文档 |
| `/admin` | SystemAdmin.vue | BOSS/STAFF | 字典/参数/模板/审计 |
| `/employees` | Employees.vue | BOSS | 员工 CRUD |
| `/ai-lab` | AiLab.vue | 全部 | AI 实验台（报修解析 + 故障诊断） |
| `/:pathMatch(.*)*` | NotFound.vue | — | 404 |

**路由守卫**：`beforeEach` 检查 `auth.isLoggedIn`，未登录重定向到 `/login?redirect={原路径}`。

**历史模式**：Hash（`createWebHashHistory`）。

### 5.2 状态管理

**唯一 Store**：`auth.js`（Pinia）

```javascript
// State
token: string
user: { roles: string[], realName: string, username: string, id: number }

// Getters
isLoggedIn, roles, hasRole(r), canManage, isBoss, isEngineer, roleLabel

// Actions
setToken, setUser, login(token, user), logout(), hydrate()
```

**持久化**：`localStorage`（`rms.token`, `rms.user`）

**数据流**：每个视图在 `onMounted()` 中调用 API，结果存入局部 `ref()` 变量，KPI 通过 `computed()` 计算。无领域 Store。

### 5.3 API 层

**单一 Axios 实例**：`src/api/http.js`

- `baseURL: '/api'`（Vite 代理 → `:8080`）
- 请求拦截器：注入 `Authorization: Bearer <token>`
- 响应拦截器：解包 `res.data.data`，401 时清除 token 并跳转登录
- 超时：可配置

### 5.4 页面清单与功能

#### Dashboard.vue（客户管理主页）
- KPI 卡片：客户总数、仪器总数、活跃合同数、本月新增任务
- 客户列表表格：名称、行业、区域、仪器数、在保数、活跃合同数
- 天眼查企业查询（新建客户时）
- 新建客户对话框

#### CustomerDetail.vue（客户详情）
- 基本信息（el-descriptions）
- 4 个 Tab：合同、仪器、站点、任务
- 站点 CRUD
- 新建合同/报修对话框

#### Tasks.vue（任务看板）
- 8 列看板：NEW → DISPATCHED → ONSITE → DIAGNOSED → REPAIRING → DONE → VERIFIED → CLOSED
- 新建报修对话框（含覆盖检查 AMC/质保期提示）

#### TaskDetail.vue（任务详情）
- 任务信息（el-descriptions）
- 状态流转按钮（根据当前状态显示下一步操作）
- 派工对话框（选择工程师）
- 成本 Tab：工时/费用/配件
- AI 诊断对话框
- 报告生成

#### ContractDetail.vue（合同详情）
- 合同信息
- 仪器覆盖列表（添加/编辑/移除，支持 Excel 导入导出）
- 上传签字 PDF
- 下载 Word 初稿

#### DataBoard.vue（数据看板）
- ECharts 图表：饼图（合同类型分布）、柱状图（月度趋势）、折线图（成本趋势）
- 即将到期合同
- 低健康度仪器
- 未覆盖客户

#### EngineerBoard.vue（角色自适应）
- 工程师视图：个人任务/KPI
- 老板视图：审批队列
- 后勤视图：未分配任务 + 待处理采购

#### Procurement.vue（采购）
- 采购申请列表
- 可展开行（明细 + 审批流 + 物流追踪）
- 3 级审批操作

#### Finance.vue（财务）
- 发票列表 + 开票
- 回款列表 + 录入
- 应收聚合（进度条显示已收/应收比例）

#### AiLab.vue（AI 实验台）
- 报修文本解析（自然语言 → 结构化字段）
- 故障诊断（品牌/型号/症状 → TOP3 原因）

### 5.5 设计令牌与 UI 规范

**字体大小令牌**（CSS Custom Properties，定义在 App.vue）：

| 令牌 | 值 |
|------|-----|
| `--rms-font-xs` | 11px |
| `--rms-font-sm` | 12px |
| `--rms-font-base` | 14px |
| `--rms-font-md` | 14px |
| `--rms-font-lg` | 16px |
| `--rms-font-xl` | 22px |
| `--rms-font-display` | 28px |

**字重令牌**：`--rms-fw-normal`(400), `--rms-fw-medium`(500), `--rms-fw-bold`(600)

**颜色令牌**：
- 文本：`--rms-c-text`, `--rms-c-text-sub`, `--rms-c-text-weak`, `--rms-c-text-placeholder`
- 背景：`--rms-c-bg`, `--rms-c-bg-card`, `--rms-c-bg-hover`, `--rms-c-bg-sidebar`, `--rms-c-bg-header`
- 语义色：`--rms-c-success`, `--rms-c-warning`, `--rms-c-danger`, `--rms-c-primary`, `--rms-c-info`
- 语义背景：`--rms-c-bg-blue`, `--rms-c-bg-green`, `--rms-c-bg-red`, `--rms-c-bg-orange`
- 边框：`--rms-c-border`, `--rms-c-scrollbar`

**暗色主题**：通过 `<html class="dark">` 切换，localStorage 持久化（`rms-theme`），首次访问尊重系统偏好。

**表格规范**：
- `th`：44px 高
- `td`：56px（小表格 52px）
- `vertical-align: middle`
- 可点击行需同时添加 `class="el-table--clickable"` 和 `@row-click`

**KPI 卡片规范**：
- 固定 110px 高
- `.kpi-label`（sm 字号，弱色）
- `.kpi-value`（display 字号，加粗，tabular-nums）
- `.kpi-sub`（xs 字号，min-height 14px 占位）

**图标规范**：仅使用 `@element-plus/icons-vue`，16px，与标签 8px 间距。main.js 中全局注册 29 个图标。

**标准页面骨架**：
```vue
<h2>标题 <el-tag size="small">副标题</el-tag></h2>
<el-row :gutter="16" class="kpi-row"><!-- KPI 卡片 --></el-row>
<el-card>
  <div class="page-toolbar"><!-- 筛选 + 操作按钮 --></div>
  <el-table><!-- 主表格 --></el-table>
</el-card>
```

### 5.6 认证流程

1. **登录**：Login.vue 提交 `{ username, password }` → `POST /auth/login` → 返回 `{ token, user }`
2. **存储**：`auth.login(token, user)` → localStorage + axios 默认 header
3. **恢复**：页面刷新时 `auth.hydrate()` 从 localStorage 恢复 Authorization header
4. **401 处理**：响应拦截器捕获 401 → 清除 token → 重定向到登录页
5. **登出**：`POST /auth/logout`（尽力调用）→ 清除 localStorage → 跳转登录

### 5.7 角色菜单矩阵

| 菜单项 | BOSS | STAFF | ENGINEER |
|--------|------|-------|----------|
| 工作台（Dashboard） | ✓ | ✓ | ✓ |
| 我的待办（My Tasks） | ✓ | ✓ | ✓ |
| 数据看板（Data Board） | ✓ | ✓ | ✗ |
| 服务任务（Tasks） | ✓ | ✓ | ✓ |
| 服务日历（Calendar） | ✓ | ✓ | ✓ |
| 采购申请（Procurement） | ✓ | ✓ | ✓ |
| 仓库库存（Warehouse） | ✓ | ✓ | ✓ |
| 财务管理（Finance） | ✓ | ✓ | ✗ |
| 知识库（Knowledge） | ✓ | ✓ | ✓ |
| AI 实验台（AI Lab） | ✓ | ✓ | ✓ |
| 员工管理（Employees） | ✓ | ✗ | ✗ |
| 系统管理（System Admin） | ✓ | ✓ | ✗ |

> 注：路由层面无角色守卫，所有已认证用户可访问所有路由。角色控制仅通过菜单可见性实现。

---

## 6. AI 服务架构

### 6.1 端点一览

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/health` | 配置健康检查（不调用 LLM） |
| GET | `/health/live` | 实时连通性检查（发送真实 ping） |
| POST | `/agent/intake` | 自然语言故障描述 → 结构化工单字段 |
| POST | `/agent/diagnose` | 品牌/型号/症状 → TOP3 原因 |

### 6.2 LLM 客户端

**文件**：`app/llm.py`

**架构**：单 `LlmClient` 类，OpenAI 兼容协议，通过环境变量切换提供商。

**核心方法**：
- `chat(messages, temperature, max_tokens, response_format_json)` → `{ content, usage, latency_ms, model }`
- `chat_json(messages)` → 同上 + `parsed`（JSON 对象）

**重试逻辑**：
- 最多 3 次（初始 + 2 次重试）
- 指数退避：0.5s, 1.0s
- 重试条件：网络错误（httpx.HTTPError）和 HTTP 5xx
- 不重试：HTTP 4xx

**错误处理**：
- 无 API key → 立即抛出 `LlmError`
- 网络失败 → `LlmError("网络异常(已重试 2 次): ...")`
- HTTP 错误 → `LlmError("LLM HTTP {status}: {body[:500]}")`
- 非 JSON → `LlmError("模型返回非 JSON: {raw[:300]}")`

### 6.3 Agent 设计

#### Intake Agent（报修录入）

**角色**：仪器维修服务公司的报修录入助手

**输入**：自然语言故障描述文本

**输出**（JSON）：
```json
{
  "brand": "Agilent",
  "model": "HP6890",
  "faultDesc": "开机报 Err 23，无法点火",
  "errorCode": "Err 23",
  "priority": "URGENT",
  "expectedTime": "尽快",
  "needFollowUp": false,
  "followUpQuestions": []
}
```

**优先级规则**：
- "着急/紧急/明天必须/影响生产" → URGENT
- "重大事故/停摆" → CRITICAL
- 其他 → NORMAL

#### Diagnosis Agent（故障诊断）

**角色**：资深仪器维修工程师，擅长快速诊断实验室分析仪器故障

**输入**：品牌、型号、症状、历史维修记录（可选）

**输出**（JSON）：
```json
{
  "topCauses": [
    { "cause": "点火线圈老化", "confidence": 0.7, "checkSteps": "..." },
    { "cause": "气体流量异常", "confidence": 0.2, "checkSteps": "..." },
    { "cause": "电路板故障", "confidence": 0.1, "checkSteps": "..." }
  ],
  "suggestedParts": [
    { "name": "点火线圈", "reason": "..." }
  ],
  "estimatedHours": 2.5,
  "safetyNotes": "..."
}
```

### 6.4 配置管理

| 环境变量 | 默认值 | 说明 |
|----------|--------|------|
| `LLM_PROVIDER` | `cloud` | 提供商标签（信息性） |
| `LLM_BASE_URL` | `https://api.lkeap.cloud.tencent.com/v1` | OpenAI 兼容端点 |
| `LLM_API_KEY` | `""` | Bearer token（空=降级模式） |
| `LLM_MODEL` | `deepseek-v3` | 模型标识 |
| `LLM_TIMEOUT_SECONDS` | `60` | HTTP 超时 |
| `AI_SERVICE_PORT` | `8000` | 服务端口 |

> **注意**：`.env.example` 中的默认值（hunyuan-2.0-instruct @ plan/v3）与 `config.py` 硬编码默认值（deepseek-v3 @ /v1）不同。`.env` 文件在运行时始终优先。

---

## 7. 数据库设计

### 7.1 表清单

共 30+ 张表，按域组织：

| 域 | 表名 | 说明 |
|----|------|------|
| **用户** | `sys_user` | 系统用户 |
| | `sys_role` | 角色（BOSS/STAFF/ENGINEER/CUSTOMER） |
| | `sys_user_role` | 用户-角色多对多 |
| **客户** | `customer` | 客户主表 |
| | `customer_contact` | 联系人 |
| | `customer_site` | 站点/地址 |
| **仪器** | `instrument_model` | 型号主数据 |
| | `instrument` | 仪器档案 |
| **合同** | `contract` | 合同 |
| | `contract_instrument` | 合同覆盖仪器 |
| | `contract_sla` | SLA 等级 |
| | `contract_template` | 合同模板 |
| **任务** | `service_task` | 服务任务 |
| | `task_engineer` | 任务-工程师多对多 |
| **工程师** | `engineer` | 工程师主数据 |
| **计划** | `service_plan` | 服务计划 |
| **库存** | `parts` | 配件目录 |
| | `inventory` | 库存水平 |
| | `inventory_flow` | 库存流水 |
| **采购** | `purchase_request` | 采购申请 |
| | `purchase_request_item` | 采购明细 |
| | `purchase_request_approval` | 审批记录 |
| **成本** | `task_timesheet` | 工时记录 |
| | `task_expense` | 费用 |
| | `task_parts_usage` | 配件消耗 |
| | `task_cost_summary` | 成本汇总 |
| **财务** | `invoice` | 发票 |
| | `payment` | 回款 |
| **报告** | `task_report` | 任务报告 |
| | `periodic_report` | 周期报告 |
| **知识库** | `knowledge_doc` | 知识文档 |
| **管理** | `dict_item` | 数据字典 |
| | `sys_param` | 系统参数 |
| | `audit_log` | 审计日志 |
| | `notification` | 通知 |
| **外部** | `enterprise_cache` | 天眼查缓存 |

### 7.2 Flyway 迁移脚本

| 版本 | 内容 |
|------|------|
| V1 | 基础 schema：用户/客户/仪器/合同/任务/计划/工程师/库存/采购/成本/财务/报告/知识/管理 |
| V2 | 用户状态字段 |
| V3 | 任务扩展 |
| V4 | 库存/采购/成本扩展 |
| V5 | 财务/报告/知识/管理扩展 |
| V6 | 企业缓存 |
| V7 | 合同模板 |
| V8 | 合同仪器额外字段（instrument_name, brand, model, serial_no, inspection_req, pm_req） |
| V9 | 审计日志 detail 字段 |
| V10 | 种子密码 hash 更新 |
| V11 | 工程师关联用户 |
| V12 | 合同维修质保月数 |
| V13 | 采购物流字段（courier_company, tracking_no, receiver_phone） |
| V14 | 采购发货时间 |
| V15 | 缺失索引 |
| V16 | 外键约束 |
| V17 | 仪器扩展字段（instrument_name, accessories, service_scope, exclude_consumables） |
| V18 | 合同仪器额外字段 |

> 所有迁移脚本兼容 H2（MODE=MySQL）和 MySQL 8.0。不使用 MySQL 专有语法和保留字。

### 7.3 种子数据

| 类型 | 数量 | 说明 |
|------|------|------|
| 用户 | 3 | boss, staff1, eng1（密码 123456） |
| 客户 | 5 | 覆盖不同行业和区域 |
| 仪器 | 7 | 分布在不同客户和站点 |
| 合同 | 5 | 含 AMC/REPAIR/RELOCATION 类型 |
| 任务 | 9 | 覆盖不同状态 |
| 配件 | 6 | |
| 采购申请 | 4 | |
| 发票 | 3 | |
| 回款 | 2 | |
| 知识文档 | 5 | |
| 字典项 | 13 | |
| 系统参数 | 5 | |
| 审计日志 | 4 | |
| 通知 | 3 | |

---

## 8. 状态机

### 8.1 服务任务状态机

```
NEW → DISPATCHED → ONSITE → DIAGNOSED → REPAIRING → DONE → VERIFIED → CLOSED
```

| 当前状态 | 可转到 | 触发方式 | 附加效果 |
|----------|--------|----------|----------|
| NEW | DISPATCHED | `POST /tasks/{id}/dispatch` + `{ engineerId }` | 设置 primary_engineer_id |
| DISPATCHED | ONSITE | `POST /tasks/{id}/transition` + `{ toStatus: "ONSITE" }` | 设置 arrived_at |
| ONSITE | DIAGNOSED | transition | — |
| DIAGNOSED | REPAIRING | transition | — |
| REPAIRING | DONE | transition | 设置 finished_at |
| DONE | VERIFIED | transition | — |
| VERIFIED | CLOSED | transition | 设置 closed_at |

**约束**：
- 仅允许单步前进，不允许跳级或回退
- CLOSED 是终态
- 工程师只能流转自己的任务
- CANCELLED 侧出口已在文档中定义但代码中尚未实现

### 8.2 合同状态机

```
DRAFT → PENDING_APPROVAL → ACTIVE → EXPIRED / TERMINATED
                  ↓
                CANCELLED
```

| 转换 | 触发 | 条件 |
|------|------|------|
| DRAFT → PENDING_APPROVAL | 提交审批 | — |
| PENDING_APPROVAL → ACTIVE | `POST /contracts/{id}/approve` | BOSS only |
| PENDING_APPROVAL → DRAFT | `POST /contracts/{id}/reject` | BOSS only |
| ACTIVE → TERMINATED | `POST /contracts/{id}/terminate` | BOSS only |

### 8.3 采购状态机

```
PENDING_REVIEW → PENDING_APPROVAL → APPROVED → PURCHASING → STOCKED
                        ↓
                      REJECTED
```

| 转换 | 触发 | 角色 |
|------|------|------|
| → PENDING_REVIEW | 创建 | 任何 |
| PENDING_REVIEW → PENDING_APPROVAL | review | BOSS |
| PENDING_APPROVAL → APPROVED | approve | BOSS |
| PENDING_APPROVAL → REJECTED | reject | BOSS |
| APPROVED → PURCHASING | start-purchase | BOSS/STAFF |
| PURCHASING → STOCKED | stock | BOSS/STAFF |

### 8.4 服务计划状态机

```
PENDING → SCHEDULED → DONE
            ↓
          SKIPPED / CANCELLED
```

---

## 9. 安全模型

### 认证

- JWT HS256，密钥可配置（自动填充到 32 字节）
- Token 含：subject=id, claims: username, realName, roles
- TTL 可配置（默认 24h）
- BCrypt 密码加密（cost 10）

### 授权

- `@RequireRole` 注解级控制
- `RoleCheckInterceptor` 检查用户是否拥有任一所需角色
- HTTP 403 JSON 响应

### 数据隔离

| 角色 | 数据范围 |
|------|----------|
| BOSS/STAFF | 全部数据 |
| ENGINEER | 仅自己的任务（`primary_engineer_id = me OR task_engineer.engineer_id = me`） |
| ENGINEER | 不可见合同金额/付款条款/签字文件 URL |

### 安全措施

- `JwtFilter` 白名单：`/auth/login`, `/h2-console/**`
- 可通过 `app.auth.enabled=false` 禁用认证（仅测试）
- 密码修改需要旧密码验证
- 管理员重置不需要旧密码

---

## 10. 部署架构

### 本地开发

```
admin-web (Vite :5173) ──代理 /api──→ backend (Spring Boot :8080) ──HTTP──→ ai-service (FastAPI :8000)
                                           │
                                           └── H2 in-memory (jdbc:h2:mem:rmsv2)
```

### 生产部署（Docker Compose）

```
Nginx (:80)
  ├── /          → admin-web (static files)
  └── /api/      → backend (:8080)
                       ├── MySQL 8.0 (:3306)
                       ├── Redis 7 (:6379)
                       ├── MinIO (:9000/:9001)
                       └── ai-service (:8000)
```

**Docker Compose 服务**：
- `mysql`：MySQL 8.0, db=rmsv2, user=rms/rms
- `redis`：Redis 7 Alpine
- `minio`：MinIO, user=minio/minio12345
- `backend`：eclipse-temurin:21-jre-alpine + app.jar
- `admin-web`：Nginx Alpine + dist 静态文件

### 暂存部署（sync-to-cmuzi.sh）

- 目标：`ubuntu@www.cmuzi.com:8022`
- 方式：tar-over-ssh（Windows Git Bash 无 rsync）
- 支持选择性部署：`back` / `front` / `ai` / `all`
- H2 数据库快照（7 份保留）
- HTTP 冒烟测试

---

## 11. 开发指南

### 常用命令

#### 后端

```bash
cd backend
./mvnw spring-boot:run                    # 启动开发服务器 :8080
./mvnw test                               # 运行全部测试（55+ @Test）
./mvnw test -Dtest=CustomerApiTests       # 运行单个测试类
./mvnw test -Dtest=CustomerApiTests#list  # 运行单个测试方法
./mvnw package                            # 打包 → target/rms-backend-0.1.0-SNAPSHOT.jar
```

> Maven 未安装，使用 Wrapper。Windows 下用 `./mvnw`，如果失败：
> ```bash
> java -classpath .mvn/wrapper/maven-wrapper.jar "-Dmaven.multiModuleProjectDirectory=$(pwd)" org.apache.maven.wrapper.MavenWrapperMain <goals>
> ```

#### 前端

```bash
cd admin-web
npm install
npm run dev          # Vite 开发服务器 :5173
npm test             # Vitest（jsdom，非 watch 模式）
npm run build        # 构建 → dist/
```

#### AI 服务

```bash
cd ai-service
python -m venv .venv && .venv/Scripts/activate    # 创建虚拟环境
pip install -r requirements.txt                     # 安装依赖
cp .env.example .env                                # 配置 LLM_API_KEY
.venv/Scripts/python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
pytest                                              # 运行全部测试
pytest tests/test_config.py                         # 运行单个文件
```

### 清理端口

```bash
for port in 8080 8000 5173; do
  for pid in $(netstat -ano | grep LISTENING | grep ":$port " | awk '{print $NF}' | sort -u); do
    taskkill //F //PID $pid
  done
done
```

### 测试配置

- **后端**：禁用认证（`app.auth.enabled=false`），H2 测试库（`jdbc:h2:mem:rmsv2test`），context-path `/`（非 `/api`），`@Transactional` 自动回滚
- **前端**：Vitest jsdom 环境，globals 模式
- **AI 服务**：pytest-asyncio auto 模式，Live 测试自动跳过（无 API key 时）

### 数据库规则

- H2 开发/测试，MySQL 生产，同一套 Flyway 脚本
- 避免 MySQL 保留字（如 `value`，已用 `item_value` 规避）
- H2 控制台：`http://localhost:8080/api/h2-console`（JDBC URL: `jdbc:h2:mem:rmsv2`）
- 新增迁移使用下一个 `V{n}__...sql` 编号

### 前端开发规则

- 新页面参考 `AmcCustomers.vue` 的骨架结构
- 状态/枚举中文标签从 `constants/status.js` 导入
- 使用设计令牌，不硬编码 font-size
- KPI 卡片固定 110px 高
- 可点击行需要 `class="el-table--clickable"` + `@row-click`
- 仅使用 `@element-plus/icons-vue` 图标
- 颜色使用 Element Plus 语义类型

---

## 12. 已实现 vs 待实现

### 已实现

| 模块 | 状态 |
|------|------|
| 认证 + RBAC（JWT + @RequireRole） | ✅ |
| 客户/站点/联系人 + 天眼查 | ✅ |
| 仪器 + 型号主数据 + Excel 导入导出 | ✅ |
| 合同（AMC/REPAIR/RELOCATION + 模板 + Word 初稿 + 签字 PDF） | ✅ |
| 服务任务（9 态状态机 + 派工 + 编辑 + ENGINEER 隔离 + AI 报修 + 覆盖判定） | ✅ |
| 工程师 | ✅ |
| 服务计划（查询） | ⚠ 自动生成引擎未完成 |
| 采购申请（3 级审批 + 物流追踪） | ✅ |
| 库存（配件 + 流水 + 手动出入库 + 任务领用一步式） | ✅ |
| 成本（工时 + 费用含自动审批 + 配件消耗 + 自动汇总） | ✅ |
| 财务（发票 + 回款 + 应收聚合） | ✅ |
| 报告（task_report，AI 起草） | ✅ |
| 知识库（doc CRUD） | ✅ RAG 未实现 |
| 系统管理（字典/参数/审计/通知/合同模板） | ✅ |
| 员工管理（CRUD + 角色 + 密码重置） | ✅ |
| 维保客户聚合 | ✅ |
| AI 网关 | ✅ |
| 覆盖判定 CoverageService | ✅ |
| 统计看板 | ✅ |
| 前端 23 个视图 | ✅ |
| 暗色主题 | ✅ |
| Docker Compose 部署 | ✅ |
| 暂存部署脚本 | ✅ |

### 待实现

| 模块 | 优先级 | 说明 |
|------|--------|------|
| 服务计划自动生成引擎 | 高 | 合同激活时铺全年巡检/PM |
| 智能调度 Agent | 中 | 候选打分 + 推荐 |
| RAG 向量检索 | 中 | Milvus + bge-large-zh，知识库目前只是 CRUD |
| 周期报告 Agent | 中 | 季度/年度报告自动生成 |
| NL2SQL Agent | 中 | 老板自然语言查报表 |
| 链接解析服务 | 中 | 淘宝/咸鱼/京东商品信息自动抽取 |
| 报告 PDF 渲染 | 高 | Markdown → PDF（WeasyPrint） |
| OCR | 低 | 铭牌/发票识别 |
| ASR | 低 | 语音输入 |
| MySQL 生产部署 | 高 | Docker 实际跑通 |
| CANCELLED 状态实现 | 低 | 状态机侧出口 |
| 前端角色路由守卫 | 低 | 当前仅菜单级控制 |

---

*文档生成时间：2026-05-08，基于代码静态分析。*
