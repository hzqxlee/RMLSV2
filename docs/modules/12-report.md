# 12 · 报告生成

## 1. 概述

**目标**：任务级报告（维修/巡检/PM/搬迁）与周期报告（月/季/半年/年）的自动 AI 生成，支撑北极星目标"报告全自动化"。

**用户价值**：工程师现场最少填字段，后勤不再手动整理，政府客户拿到标准化专业报告。

## 2. 数据模型

### 2.1 `report_template` 报告模板

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| code | S(50) UK | 是 | 模板编码 |
| name | S(100) | 是 | 显示名 |
| report_type | S(30) | 是 | `TASK_REPAIR`/`TASK_INSPECTION`/`TASK_PM`/`TASK_RELOCATION`/`PERIOD_MONTHLY`/`PERIOD_QUARTERLY`/`PERIOD_SEMI_ANNUAL`/`PERIOD_ANNUAL`/`CUSTOM` |
| target_audience | S(50) | 否 | `GOVERNMENT_STANDARD`/`INTERNAL`/`CUSTOM` |
| sections | JSON | 是 | 章节结构化配置 |
| prompt_template | T | 否 | LLM prompt 模板 |
| header_logo_url | S(500) | 否 | |
| footer_text | S(300) | 否 | 公章/联系方式 |
| customer_specific | BI | 否 | 如绑定特定客户 |
| is_default | TI | 是 | 同 report_type 仅一条为默认 |
| status | TI | 是 | 1=启用 0=停用 |

### 2.2 `task_report` 任务级报告

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| task_id | BI FK | |
| template_id | BI FK | |
| content_json | JSON | 结构化内容（章节+段落+图） |
| content_md | T | Markdown 渲染版 |
| pdf_url | S(500) | 生成的 PDF |
| generated_at | DT | |
| edited_by | BI | 手工编辑痕迹 |
| edited_at | DT | |
| sent_to_customer | TI | 是否已推送 |
| sent_at | DT | |
| version | I | 每次重新生成递增 |

### 2.3 `periodic_report` 周期报告

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| contract_id | BI FK | 是 | |
| template_id | BI FK | 是 | |
| cycle_type | S(20) | 是 | MONTHLY/QUARTERLY/SEMI_ANNUAL/ANNUAL/CUSTOM |
| period_start | D | 是 | |
| period_end | D | 是 | |
| data_snapshot | JSON | 否 | 统计数据快照（含 SLA、故障分布、成本等） |
| content_md | T | 否 | |
| pdf_url | S(500) | 否 | |
| status | S(20) | 是 | `DRAFT`（AI 起草）/`REVIEWED`（已审阅）/`SENT`（已发送） |
| generated_at | DT | 否 | |
| reviewed_by | BI | 否 | |
| reviewed_at | DT | 否 | |
| sent_at | DT | 否 | |
| sent_channel | S(20) | 否 | `MINIAPP`/`EMAIL`/`DOWNLOAD_ONLY` |
| remark | T | 否 | |

### 2.4 `report_chart` 报告内图表缓存

| id | report_id | chart_type | chart_data(JSON) | image_url |

生成的图表 PNG 缓存以便多次使用。

## 3. 业务规则

### 3.1 任务级报告触发

- 工程师点"完工" → 后端自动触发 `POST /api/tasks/{id}/generate-report`
- 也可在任何时候手动触发重新生成（会累加 version）

### 3.2 周期报告触发

- 定时触发：季度末 `0 0 3 1 1,4,7,10 ?`（每季度首日凌晨 3 点）扫描上季度所有 ACTIVE 合同，批量生成 DRAFT
- 手动触发：后勤在合同详情页点"生成季报"

### 3.3 数据收集范围

**任务级报告**收集：

- service_task 基本信息
- task_diagnosis
- task_parts_usage / task_consumable_usage
- task_timesheet（工时汇总）
- task_worklog（照片、备注）
- task_acceptance（签字、评分）
- 合同 SLA 参照
- 同仪器历史维修对比

**周期级报告**收集：

- 该合同周期内所有 task
- 每项服务类型的次数统计
- SLA 达成率
- 故障分类分布（按 diagnosis.final_cause 聚合）
- 配件使用清单（我方承担）
- 工程师投入
- 去年同期对比（第二年起）
- 下周期建议（AI 生成）

### 3.4 报告章节结构

**任务级默认章节**：

1. 任务概况
2. 故障现象
3. 诊断分析
4. 处理过程
5. 更换配件清单
6. 测试结果
7. 现场照片
8. 客户签字
9. 工程师签章

**季度报告默认章节**：

1. 服务概况（覆盖仪器、次数、类型分布）
2. SLA 达成分析
3. 故障与维修明细
4. 故障分布分析（含图）
5. 本季度配件使用（我方承担）
6. 工程师投入
7. 下季度建议
8. 附：所有维修报告清单

每个章节的生成方式：

- **数据章节**（1、2、5、6、8）：SQL 聚合 + 模板插值，不走 LLM
- **分析章节**（3、4、7）：LLM 基于数据 + 历史对比生成

### 3.5 AI 生成流程

```text
1. 收集数据 → struct
2. 选模板 → sections 配置
3. 按 section 循环：
    if section.type == 'DATA':
        render by template engine (Handlebars)
    elif section.type == 'AI_ANALYSIS':
        call LLM with prompt + data → markdown
    elif section.type == 'CHART':
        matplotlib 服务生成 PNG → 嵌入
4. 拼装 markdown
5. WeasyPrint / wkhtmltopdf 渲染 PDF
6. 上传 MinIO → 回写 pdf_url
```

### 3.6 编辑与重新生成

- 后勤/老板可在 Web 打开报告 → Markdown 编辑器改
- 编辑后 `edited_at` 更新，`content_md` 覆盖
- 重新"AI 生成"会清空编辑，version++

### 3.7 推送客户

- 客户小程序：报告列表中显示；点开在线查看 + 签字（任务级）
- 邮箱：PDF 附件
- 链接式：生成短链，短信发送（用于非绑定小程序客户）

## 4. API 契约

### 4.1 模板

- `GET /api/report-templates?type=`
- `POST /api/report-templates`
- `PUT /api/report-templates/{id}`

### 4.2 任务级

- `POST /api/tasks/{id}/generate-report` 触发 AI 生成
- `GET /api/tasks/{id}/report` 最新报告
- `GET /api/tasks/{id}/reports` 所有版本
- `PUT /api/task-reports/{id}` 编辑
- `GET /api/task-reports/{id}/pdf` 下载
- `POST /api/task-reports/{id}/send-customer`

### 4.3 周期报告

- `POST /api/contracts/{id}/generate-periodic-report` Body `{ cycleType, periodStart, periodEnd }`
- `GET /api/periodic-reports?contractId=&cycleType=&status=&page=`
- `GET /api/periodic-reports/{id}`
- `PUT /api/periodic-reports/{id}` 编辑
- `POST /api/periodic-reports/{id}/approve` 审阅通过
- `POST /api/periodic-reports/{id}/send` Body `{ channels: [...] }`
- `GET /api/periodic-reports/{id}/pdf`

### 4.4 定时任务触发（内部）

- 季度末批处理 `cron: 0 0 3 1 1,4,7,10 ?`
- 月度 `0 0 3 1 * ?`
- 年度 `0 0 3 1 1 ?`

## 5. 前端交互

### 5.1 报告中心

主文档 §10.10。

### 5.2 任务详情报告 Tab

- 当前版本 PDF 预览
- 版本历史（点切换）
- [编辑] [重新 AI 生成] [推送客户]

### 5.3 合同详情报告 Tab

- 季报/年报历史列表
- 下一份即将生成的草稿提示

## 6. 边界与异常

1. **数据缺失**：某任务无照片、无签字时，报告对应章节"数据缺失，请人工补充"
2. **LLM 超时**：单 section 超 30 秒 → 降级为纯模板生成
3. **PDF 生成失败**：保留 markdown，标 pdf_failed，后勤可手动重试
4. **模板变更不影响历史**：已生成报告保留当时模板快照
5. **客户拒签**：任务报告 VERIFIED 可推迟，周期报告不影响
6. **跨年度季报**：Q1 生成时包含上年 12 月部分（通常不建议，走年报）

## 7. AI 集成点

### 7.1 任务级报告 Agent

见 `14-ai-agents.md` §8.3。

### 7.2 周期报告 Agent

输入：合同 ID、周期、聚合数据
输出：分章节 markdown

### 7.3 政府专用语气

模板可绑定目标受众：`GOVERNMENT_STANDARD` 自动使用更正式、结构化的表述；`INTERNAL` 可口语化。

## 8. 测试要点

- 各类型任务报告章节完整
- 周期报告数据聚合正确
- LLM 失败的降级
- PDF 中文字体
- 图表嵌入
- 推送客户状态链
- 定时任务不重复触发

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
