# RMSV2 · 仪器维修服务管理系统

> 基于 AI 的维修服务管理平台。面向政府客户，主营包年维保 + 维修 + 搬迁。

## 目录结构

```
RMSV2/
├── backend/              Spring Boot 3 后端（Java 21 + MyBatis-Plus + Flyway）
├── admin-web/            Vue 3 + Vite + Element Plus 管理台
├── prototype/            可交互原型（单文件 HTML，免安装打开）
├── deploy/               Docker Compose 部署
├── docs/
│   ├── RMSV2-开发文档.md    系统总览
│   └── modules/            15 个模块的开发级规格（字段/API/状态机）
└── README.md
```

## 当前状态（MVP P0 骨架）

已落地：

- 后端 Spring Boot 项目（Java 21），可编译、可测试
- Maven Wrapper（无需本地安装 Maven）
- 数据库迁移：H2（开发/测试） + MySQL（生产），同一套 Flyway 脚本
- 种子数据：5 客户 / 7 仪器 / 5 合同 / 8 仪器型号
- CRUD 实现：客户 / 仪器 / 合同
- 测试：19 个集成测试全部通过
- 前端 Vue 3 管理台脚手架（工作台、客户、仪器、合同列表页）
- 前端单元测试通过
- Docker Compose 部署文件（MySQL + Redis + MinIO + Backend + Admin-Web）

未落地（需后续迭代）：

- 服务任务 / 服务计划 / 派工 / 成本管理
- 仓库采购 / 财务 / 报告生成
- AI 服务（Qwen 32B 本地部署、RAG、Agent 编排）
- uni-app 工程师 App 和老板 App
- 微信小程序

## 快速启动（开发模式）

### 后端

```bash
cd backend
./mvnw spring-boot:run
# 服务启动在 http://localhost:8080
# H2 控制台: http://localhost:8080/api/h2-console (JDBC URL: jdbc:h2:mem:rmsv2)
```

### 前端

```bash
cd admin-web
npm install
npm run dev
# 访问 http://localhost:5173
# 前端通过 Vite 代理把 /api 请求转到后端 :8080
```

### 跑测试

```bash
cd backend && ./mvnw test      # 19 个测试
cd admin-web && npm test        # 2 个测试
```

## 生产部署

```bash
cd deploy
docker compose up -d
```

需先在 backend 执行 `./mvnw package` 生成 jar。

## 原型与设计文档

- 可交互原型：`prototype/index.html`（双击打开）
- 系统总览：`docs/RMSV2-开发文档.md`
- 模块详细规格：`docs/modules/00-index.md`

## 默认账号（种子数据）

| 用户 | 密码 | 角色 |
| --- | --- | --- |
| boss | 123456 | 老板 |
| staff1 | 123456 | 后勤 |
| eng1 | 123456 | 工程师 |

注：登录功能在 P0 骨架中尚未实现，当前 API 无鉴权（见 `docs/modules/01-auth-permission.md` 为下阶段任务）。
