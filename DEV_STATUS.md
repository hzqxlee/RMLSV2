# RMSV2 开发进度快照

**最后更新**：2026-05-08（Codex 审查修复交接版）

> 会话重启后，让 Claude 先读这份文件即可快速接续。细节请对照 `memory/` 中的长期记忆。

## 2026-05-08 Codex 交接（已完成）

本轮按“逐行审查 + 直接修完”的方式处理了核心 bug、权限漏洞、逻辑断点和易用性问题。Claude Code 下次接手时请优先遵守下面这些新事实：

- **ENGINEER 数据隔离已收口**：新增 `TaskAccessService`，工程师身份统一按 `engineer.id` 解析，不再把 `sys_user.id` 当工程师 ID。任务列表、详情、诊断、工时、验收、报价、成本、打卡、附件等任务子资源都要经过访问校验。
- **任务分派支持主工程师 + 多工程师**：工程师可见范围是 `primary_engineer_id = me OR task_engineer.engineer_id = me`。新接口不能只按 `primary_engineer_id` 过滤。
- **成本/库存链路已统一**：新增 `TaskCostService` 作为配件领用、库存流水、库存扣减、任务成本重算的唯一主路径。配件/耗材出库必须绑定任务；仓库出库 UI 已改为必选任务。
- **费用审批会重算成本**：费用新增、审批、驳回后都会触发任务成本汇总，避免合同/客户毛利滞后。
- **服务计划闭环已补齐**：合同生成巡检/PM 计划时会限制在合同起止日期内；计划生成的任务完成、核验或取消后会回写计划状态。
- **合同/财务关键逻辑已修**：合同审批人以后端当前登录人为准；合同台账收入纳入包年合同金额；发票只能从 `DRAFT` 开票，已有发票号不再被覆盖。
- **通知隐私已修**：普通用户只能看和标记自己的通知，BOSS/STAFF 才能查看他人通知。
- **前端请求已统一**：admin-web 除 `src/api/http.js` 外不再直接使用 axios；blob 下载走 `httpBlob/httpGetBlob/httpPostBlob`，避免被 `R<T>` 解包破坏文件流。
- **移动端字段已对齐后端**：诊断用 `finalCause/recurrenceRisk`，验收用 `customerSignerName/customerSignerPhone`；工程师费用列表不再从前端传 `engineerId`，由后端按当前账号隔离。
- **任务状态已按 11 状态同步**：移动端状态常量补齐 `EN_ROUTE`、`QUOTING`。
- **Flyway 已兼容 H2/MySQL**：`V19`-`V23` 移除了 `ADD COLUMN IF NOT EXISTS`、`CREATE INDEX IF NOT EXISTS`、`DATEADD` 等不兼容写法。
- **合同台账金额回归已加测试**：`HT202604-0012` 的 `/contracts/1/ledger` 必须返回 `contractAmount=480000.00`，并把包年合同金额计入收入/毛利，避免 48 万被误看成 480。

已验证：

- Backend：`backend/.\mvnw.cmd test` 通过，66 tests。
- Admin Web：`admin-web/npm run build` 通过；`admin-web/npm test` 通过，2 tests。
- AI Service：全局 `pytest` 不在 PATH，系统 Python 缺 pytest；使用 `ai-service/.venv/Scripts/python.exe -m pytest` 通过，2 passed / 3 skipped。
- Mobile：本机 `mobile/node_modules` 和 `.bin/uni.cmd` 不存在，无法本地构建；代码层字段和接口已按后端约束修正。

## 当前运行状态

三个服务的启动命令：

```bash
# 1) Backend
cd d:/code/RMSV2/backend
java -jar target/rms-backend-0.1.0-SNAPSHOT.jar &

# 2) AI Service
cd d:/code/RMSV2/ai-service
.venv/Scripts/python -m uvicorn app.main:app --host 127.0.0.1 --port 8000 &

# 3) Admin Web
cd d:/code/RMSV2/admin-web
npm run dev &
```

访问：**`http://localhost:5173`** → 自动跳 `/login`，用 `boss / 123456` 登入。

端口：8080 后端 / 8000 AI / 5173 前端。清残留进程用 netstat + taskkill。

## v2 期间（用户/IDE）的重大变更

### 后端新增

- ✅ **`com.rms.auth` 包**：JWT 签发 + `@RequireRole` 注解 + `Roles` 常量 + `AuthContext` ThreadLocal 当前用户
- ✅ **所有 Controller 加 `@RequireRole`**：粗粒度按 BOSS/STAFF/ENGINEER 限制，方法级再细化
- ✅ **`com.rms.coverage.CoverageService`**：判定仪器是 AMC 在保 / 维修质保期内 / 无覆盖 — AI 报修和新建报修都用
- ✅ **服务任务**：
  - `update()` 编辑接口（仅 NEW/DISPATCHED 可改 faultDesc/priority/isFree/contractId/remark/expectedArriveAt）
  - ENGINEER 数据隔离：按 `engineer.id` 校验 `primary_engineer_id = me OR task_engineer.engineer_id = me`，detail/子资源越权 403
  - AI 报修必须命中已建档仪器 + 走覆盖判定
- ✅ **库存领用**：`POST /api/cost/task/{id}/parts-usage` 一步完成（扣库存 + 写流水 + 写 task_parts_usage + 重算成本）
- ✅ **采购**：approve/reject 改为 BOSS only；review 改为 BOSS/STAFF
- ✅ **合同**：
  - `POST /api/contracts/{id}/upload-signed`（签字 PDF 上传）
  - `POST /api/contracts/{id}/draft-docx`（生成合同初稿 Word）
  - 合同模板表 + 我方乙方信息 sys_param
- ✅ **客户**：天眼查查询接口（`POST /api/customers/lookup` 推测）

### 前端新增

- ✅ **登录页** `/login` + `useAuthStore` (Pinia) + `localStorage` 持久化 token
- ✅ **路由守卫**：未登录跳 `/login`；公开页用 `meta.public` 标记
- ✅ **顶栏用户菜单**：显示当前用户 + 角色 + 退出登录
- ✅ **菜单按角色显隐**：`canManage`（BOSS/STAFF）/ `canSeeAssets`（含 ENGINEER）
- ✅ **客户管理**：新增对话框 + 天眼查查询联想
- ✅ **仪器管理**：新增对话框 + 选客户后联动加载站点 + 客户筛选
- ✅ **合同管理**：新增对话框 + 内置模板下拉 + 维修质保期字段 + 下载初稿 Word
- ✅ **合同详情**：上传已签 PDF + 下载初稿/已签
- ✅ **服务任务**：新建报修 dialog（含覆盖检查 AMC/质保期提示） + 任务编辑 dialog
- ✅ **任务详情**：到达/开始/结束打卡按钮 + 配件领用 dialog（联动库存）+ 差旅费用 dialog
- ✅ **维保客户详情**：仪器清单批量勾选 + 二维码批量打印（含 3 种尺寸）
- ✅ **仓库**：手动入库 + 绑定任务出库 dialog（出库不允许脱离任务）
- ✅ **系统管理**：新增"合同配置" Tab（乙方信息 + 模板管理）

### 我（本会话）的最近改动

- ✅ 成本明细：把"差旅 / 邮寄费 / 其他费用"拆为 3 个并列条目（不再混淆）
- ✅ 添加费用 dialog：用 `el-option-group` 分 差旅/邮寄/其他 三组
- ✅ TOLL 中文 label：`过路费` → `高速费`
- ✅ Tab 重命名：`差旅明细` → `费用明细`，加分类色签列
- 🐛 **修复关键 bug**：TaskDetail.vue 里 `const fmt` 重复声明（金额版覆盖了日期版），导致点任务直接报 SyntaxError 无法打开。已分离为 `fmt`(日期) + `fmtMoney`(金额)

## 已完成模块（按文档对齐度）

### 后端

| 模块 | 状态 |
| --- | --- |
| 认证 + RBAC（JWT + @RequireRole） | ✅ |
| 客户/站点/联系人 + 天眼查 | ✅ |
| 仪器 + 型号主数据 | ✅ |
| 合同（AMC/REPAIR/RELOCATION + 模板 + Word 初稿 + 签字 PDF） | ✅ |
| 服务任务（11 状态机 + 派工 + 编辑 + ENGINEER 隔离 + AI 报修 + 覆盖判定） | ✅ |
| 工程师 | ✅ |
| 服务计划（自动生成 + 查询 + 任务完成/取消回写） | ✅ |
| 采购申请（三级审批） | ✅ |
| 库存（配件 + 流水 + 手动出入库 + 任务领用一步式） | ✅ |
| 成本（timesheet + expense 含邮寄/其他 + parts_usage + 自动 summary） | ✅ |
| 财务（发票 + 回款 + 应收聚合） | ✅ |
| 报告（task_report，AI 起草） | ✅ |
| 知识库（doc CRUD） | ✅ RAG 未做 |
| 系统管理（字典/参数/审计/通知/合同模板） | ✅ |
| 维保客户聚合 | ✅ |
| AI 网关 | ✅ |
| 覆盖判定 CoverageService | ✅ |

65 个后端测试已通过（2026-05-08）。

### AI 服务（Python / FastAPI / 腾讯 LKE AP）

- ✅ LlmClient 抽象（OpenAI-compatible，切本地只换 .env）
- ✅ Intake Agent（自然语言 → 结构化工单字段）
- ✅ Diagnose Agent（品牌+型号+现象 → TOP3 原因）

模型：`hunyuan-2.0-instruct`。端点：`https://api.lkeap.cloud.tencent.com/plan/v3`。

### 前端

17 个 view（含 `Login.vue`）。所有页面遵循统一设计令牌（h2 + KPI 4 卡 + 主表/卡）。

## 仍未完成

按文档对照（排除手机 App + 小程序）：

- ❌ **智能调度 Agent**（候选打分 + 推荐）
- ❌ **RAG 向量检索**（Milvus + bge-large-zh），知识库目前只是 CRUD
- ❌ **周期报告 Agent**（季度/年度报告自动生成）
- ❌ **NL2SQL Agent**
- ❌ **链接解析服务**（淘宝/咸鱼/京东商品信息自动抽取）
- ❌ **报告 PDF 渲染**（WeasyPrint 实际生成可下载 PDF）
- ❌ **OCR**（铭牌/发票识别）
- ❌ **ASR**（语音输入）
- ❌ **MySQL 生产部署 + Docker 实际跑通**

## 推荐下一步（按 ROI 排序）

1. **报告 PDF 实际渲染** — Markdown → PDF（jsPDF/server-side WeasyPrint），政府客户核心诉求
2. **采购链接解析** — AI 自动识别淘宝/咸鱼商品信息（替代手填），业务特色
3. **NL2SQL Agent** — 老板自然语言查报表
4. **MySQL + Docker 实际跑通** — 切到生产态部署
5. **向量库 + RAG** — 诊断助手升级为有历史案例的 LLM
6. **测试补全** — 继续补移动端/关键权限场景自动化测试

## 关键陷阱（避免重蹈）

- **`<script setup>` 同名 const 冲突**：TaskDetail.vue 曾因新加 `const fmt` 与原有 `const fmt`（日期版）冲突，整个组件崩。新加 helper 必须先 `grep "^const xxx"`
- **H2 保留字**：`value` 已规避（dict_item 用 `item_value`）。新加列名先查 H2 关键字
- **MyBatis-Plus 分页**：`PaginationInnerInterceptor` 必须注册（已在 MybatisPlusConfig）
- **Logic-delete 全局配置**：已移除，避免 status 字段误被当作软删字段（Contract 的 status 是状态枚举，不是 0/1）
- **mvnw**：本机无 Maven，全用 `java -classpath .mvn/wrapper/maven-wrapper.jar ... MavenWrapperMain` 启动

## 文件定位速查

- 总览：`docs/RMSV2-开发文档.md`
- 模块详细规格：`docs/modules/00-index.md`（15 份）
- 设计原型（静态）：`prototype/index.html`
- UI 设计令牌：`admin-web/src/App.vue` 的 `<style>` 部分
- DDL：`backend/src/main/resources/db/migration/V{1..5}*.sql`
- 认证：`backend/.../auth/*.java` + `admin-web/src/stores/auth.js` + `admin-web/src/views/Login.vue`
- AI Agent prompt：`ai-service/app/agents/*.py`
- 后端测试：`backend/src/test/java/com/rms/*.java`

## 种子账号

- **boss / 123456** / 老板（全权限）
- **staff1 / 123456** / 后勤（除审批/系统管理外全部）
- **eng1 / 123456** / 工程师（仅自己被派任务）

种子数据规模：5 客户 / 7 仪器 / 5 合同 / 9 任务 / 6 配件 / 4 采购申请 / 3 发票 / 2 回款 / 5 知识文档 / 13 字典项 / 5 系统参数 / 4 审计日志 / 3 通知。

---

**下次继续开发**：告诉 Claude "读 `d:/code/RMSV2/DEV_STATUS.md` 和 `memory/`" 即可恢复完整上下文。
