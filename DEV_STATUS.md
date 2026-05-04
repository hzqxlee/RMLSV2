# RMSV2 开发进度快照

**最后更新**：2026-04-17（v2 — 含 JWT 登录 + 多个新建表单 + coverage 服务等）

> 会话重启后，让 Claude 先读这份文件即可快速接续。细节请对照 `memory/` 中的长期记忆。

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
  - ENGINEER 数据隔离：kanban 和 list 自动 `WHERE primary_engineer_id = me`，detail 越权 403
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
- ✅ **仓库**：手动入库 + 手动出库 dialog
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
| 服务任务（9 状态机 + 派工 + 编辑 + ENGINEER 隔离 + AI 报修 + 覆盖判定） | ✅ |
| 工程师 | ✅ |
| 服务计划（查询） | ⚠ 自动生成引擎仍未做 |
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

19 个集成测试历史是绿的（auth 加上后可能需要补 mock，下次确认）。

### AI 服务（Python / FastAPI / 腾讯 LKE AP）

- ✅ LlmClient 抽象（OpenAI-compatible，切本地只换 .env）
- ✅ Intake Agent（自然语言 → 结构化工单字段）
- ✅ Diagnose Agent（品牌+型号+现象 → TOP3 原因）

模型：`hunyuan-2.0-instruct`。端点：`https://api.lkeap.cloud.tencent.com/plan/v3`。

### 前端

17 个 view（含 `Login.vue`）。所有页面遵循统一设计令牌（h2 + KPI 4 卡 + 主表/卡）。

## 仍未完成

按文档对照（排除手机 App + 小程序）：

- ❌ **服务计划自动生成引擎**（合同激活时铺全年巡检/PM）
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

1. **服务计划自动生成引擎** — 合同激活时铺全年计划，真实体现 AMC 主营业务
2. **报告 PDF 实际渲染** — Markdown → PDF（jsPDF/server-side WeasyPrint），政府客户核心诉求
3. **采购链接解析** — AI 自动识别淘宝/咸鱼商品信息（替代手填），业务特色
4. **NL2SQL Agent** — 老板自然语言查报表
5. **MySQL + Docker 实际跑通** — 切到生产态部署
6. **向量库 + RAG** — 诊断助手升级为有历史案例的 LLM
7. **测试补全** — auth 加上后旧测试可能需要补 token，重新验证全绿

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
