# 14 · AI 网关与 Agent 详解

## 1. 概述

**架构定位**：AI 作为一个独立的 Python 微服务（`ai-service/`），后端 Java 通过 `rms-ai-gateway` 调用。

**全私有化**：所有模型本地部署，不走公网。

**6 个 Agent**：

1. 报修 Agent（Intake）
2. 诊断 Agent（Diagnosis, RAG）
3. 报告 Agent（Report）
4. 调度 Agent（Dispatch）
5. 年报/周期报告 Agent（Periodic）
6. NL2SQL Agent（Report Query）

另有基础能力 OCR、ASR、链接解析、发票识别等作为"工具"供 Agent 调用。

## 2. 服务架构

```text
┌──────────────────────────────────────────────────────┐
│ Java Backend                                          │
│   rms-ai-gateway (HTTP client)                        │
└──────────────┬───────────────────────────────────────┘
               │ REST / gRPC
               ▼
┌──────────────────────────────────────────────────────┐
│ Python ai-service (FastAPI)                           │
│                                                      │
│   /api/agent/intake        → IntakeAgent             │
│   /api/agent/diagnose      → DiagnosisAgent          │
│   /api/agent/report/task   → TaskReportAgent         │
│   /api/agent/report/periodic → PeriodicReportAgent   │
│   /api/agent/dispatch      → DispatchAgent           │
│   /api/agent/nl2sql        → Nl2SqlAgent             │
│                                                      │
│   /api/tool/ocr            → PaddleOCR               │
│   /api/tool/asr            → FunASR                  │
│   /api/tool/parse-link     → LinkParser              │
│   /api/tool/embed          → bge-large-zh            │
│                                                      │
│   /api/llm/completion      → vLLM (Qwen2.5-32B)      │
│   /api/llm/vision          → Qwen2.5-VL-7B           │
└──────────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────┐
│ Milvus 向量库                                          │
│ MinIO 文件存储                                         │
│ MySQL 只读从库（Agent 读数据用）                        │
└──────────────────────────────────────────────────────┘
```

## 3. 模型部署

| 模型 | 用途 | 部署 | GPU 需求 |
| --- | --- | --- | --- |
| Qwen2.5-32B-Instruct (AWQ 量化) | 通用 LLM | vLLM, tensor_parallel=2 | 2×RTX4090 或 1×A100-40G |
| Qwen2.5-VL-7B | 视觉理解 | vLLM | 1×RTX4090 |
| bge-large-zh-v1.5 | 向量编码 | sentence-transformers | CPU 可 / GPU 更快 |
| PaddleOCR | OCR | CPU | CPU |
| FunASR | 语音识别 | PyTorch | 可 CPU，GPU 更快 |

**推理规格**：单用户并发 ~5，每请求 avg 3s，p95 8s。

## 4. AI 网关统一约定

### 4.1 请求/响应格式

```json
POST /api/agent/{agentName}
Headers:
  Authorization: Bearer <backend-service-token>
  X-User-Id: 123
  X-Trace-Id: uuid
Body:
  { "input": {...}, "context": {...}, "options": { stream: false, timeout: 30 } }

Response:
  { "code": 0, "data": {...}, "usage": { tokens, latencyMs } }
```

### 4.2 日志

每次调用写 `ai_log` 表：agent_name, user_id, task_id, prompt (摘要), response (摘要), tokens, latency_ms。

### 4.3 限流

- 每用户每分钟最多 30 次 Agent 调用
- 每 IP 每分钟 100 次
- 超限返回 429

### 4.4 错误处理

- LLM 超时 → 重试 1 次 → 降级（可能返回模板化结果）
- 向量库不可用 → 降级到关键词搜索
- OCR/ASR 失败 → 返回原始文件 URL，让前端提示手动填

## 5. Agent 详解

### 5.1 报修 Agent（Intake）

**目标**：把自然语言/语音/图片转成结构化任务字段。

**输入**：

```json
{
  "instrumentQr": "RMS-7F3A2B1C",  // 可选（扫码来）
  "customerId": 1,                  // 可选（后勤录入）
  "text": "HP6890 开机报错 Err 23 点火不成功",  // 可选
  "audioUrl": "minio://...",        // 可选
  "imageUrls": ["minio://..."]      // 可选
}
```

**流程**：

```text
1. 解析仪器
   - 若有 instrumentQr: 直接查库
   - 若有 imageUrl 含铭牌: 调 VL 模型识别
   - 若仅文字: LLM 抽取品牌/型号

2. 收集主诉
   - 若 audioUrl: ASR 转写 → text
   - 若 imageUrls 含故障画面: VL 生成描述
   - 合并为 fault_desc

3. 结构化抽取（LLM）
   prompt: "从下述文字中抽取：品牌、型号、故障现象、报错码、紧急度、期望时间"
   → JSON

4. 查合同
   - 若仪器属于 ACTIVE AMC → is_free 判断 + SLA 时效

5. 反问补全（可选）
   - 若关键信息缺失，返回 followUpQuestions 让前端追问

6. 预诊断（调用 Diagnosis Agent）
   - 返回 topCauses + suggestedParts

7. 输出：
   {
     "instrumentId": ...,
     "customerId": ...,
     "contractId": ...,
     "isFree": true,
     "faultDesc": "...",
     "priority": "URGENT",
     "expectedArriveAt": "...",
     "slaArriveDeadline": "...",
     "preDiagnosis": { topCauses: [...], suggestedParts: [...] },
     "followUpQuestions": ["最近是否换过气瓶？"]
   }
```

**Prompt 模板**（结构化抽取）：

```text
你是维修服务录入助手。请从客户描述中抽取以下字段：
- 仪器品牌（brand）
- 仪器型号（model）
- 故障现象（faultDesc, 完整描述）
- 报错码（errorCode, 如 Err 23）
- 紧急度（priority: NORMAL/URGENT/CRITICAL）
- 期望处理时间（expectedTime: 如"下午"/"尽快"）

仅返回 JSON，不要解释。

客户描述：
"""
{{text}}
"""
```

### 5.2 诊断 Agent（Diagnosis, RAG 核心）

**目标**：根据故障现象检索历史案例 + 手册，给出 TOP3 可能原因 + 建议配件。

**输入**：

```json
{
  "instrumentId": 42,
  "symptom": "开机报错 Err 23 点火不成功",
  "imageUrl": "minio://...",  // 可选现场照片
  "topK": 12
}
```

**流程**：

```text
1. 加载仪器上下文
   instrument = db.query(id)
   modelMaster = db.query(instrument.model_master_id)

2. 多路召回
   a) 向量检索 knowledge（filter by brand/model）
      query = f"{instrument.brand} {instrument.model} {symptom}"
      chunks = knowledge.search(query, topK=topK*3)
   b) 关键词检索（MySQL FULLTEXT）补充
   c) 型号级典型故障表（instrument_model.typical_fault_tags）匹配

3. 视觉分析（若有 imageUrl）
   vl_result = qwen_vl.analyze(imageUrl, prompt="这是维修现场照片，描述可见故障信息")
   symptom += vl_result

4. Rerank（跨源合并打分，见 knowledge-base §3.6）

5. LLM 推理
   prompt 见下
   返回 structured JSON

6. 后处理
   - 配件建议 SKU 到 parts 主档验证存在性
   - 若某配件缺货，在建议里标注
   - 附 AI 使用的案例 ID 列表（供溯源）

7. 输出：
   {
     "topCauses": [
       { "cause": "点火线圈故障", "confidence": 0.62, "evidence": "基于 12 条相似案例" },
       { "cause": "空气滤芯堵塞", "confidence": 0.23 },
       { "cause": "检测器污染", "confidence": 0.15 }
     ],
     "suggestedParts": [
       { "partsId": 123, "sku": "P-IGN-6890", "name": "点火线圈 G1530-xx", "stockQty": 3, "estimatedQty": 1 }
     ],
     "estimatedHours": 1.5,
     "referenceCases": [ { "taskId": 102, "title": "...", "closedAt": "2026-02-18" } ],
     "referenceManualPages": [ { "docId": 8, "page": 142, "snippet": "..." } ]
   }
```

**Prompt 模板**（诊断推理）：

```text
你是资深仪器维修工程师。根据以下信息给出故障诊断建议：

## 仪器
品牌: {{brand}}
型号: {{model}}

## 现象
{{symptom}}

## 历史相似案例
{{for each case:}}
- 案例 #{{caseId}}: 现象 [{{caseSymptom}}] → 诊断 [{{caseCause}}] → 更换 [{{caseParts}}]

## 厂商手册相关段落
{{manual_chunks}}

请给出最可能的 3 个故障原因（附置信度），每个原因列出建议更换的配件 SKU 和预计工时。
必须以以下 JSON 格式返回，不要解释：
{
  "topCauses": [
    {"cause": "...", "confidence": 0.x, "evidence": "基于 X 条案例"}
  ],
  "suggestedParts": [{"sku": "...", "qty": 1}],
  "estimatedHours": 1.5
}
```

### 5.3 报告 Agent（Task Report）

**目标**：根据任务数据生成结构化服务报告。

**输入**：

```json
{ "taskId": 42, "templateId": 5, "regenerate": true }
```

**流程**：

```text
1. 加载数据
   task = db.full(taskId)  // 含 diagnosis / parts / timesheet / worklog / acceptance

2. 选模板 → sections 配置

3. 逐章节生成
   for section in template.sections:
     if section.type == 'DATA':
       html = handlebars.render(section.template, task)
     elif section.type == 'AI_ANALYSIS':
       html = llm.generate(section.prompt, task data) → markdown
     elif section.type == 'CHART':
       imgUrl = chartService.generate(section.chart, task data)
     elif section.type == 'PHOTO_GALLERY':
       html = render photos from worklog

4. 组装 markdown 全文

5. 调 WeasyPrint 渲染 PDF

6. 上传 MinIO → URL 回写 task_report
```

**Prompt 模板**（分析章节示例 - 故障分析）：

```text
根据以下维修任务数据，写一段"故障分析"报告章节（150-300 字，正式书面语）：

## 任务信息
仪器: {{brand}} {{model}}
故障现象: {{faultDesc}}
诊断结论: {{finalCause}}
处理方案: {{solution}}

## 同仪器历史维修
{{#each history}}
- {{date}}: {{cause}}
{{/each}}

要求：说明本次故障成因、处理思路、是否与历史故障相关；避免套话，数据驱动。仅输出 markdown 段落，不带标题。
```

### 5.4 调度 Agent（Dispatch）

**目标**：为待派任务推荐最佳工程师。

**输入**：

```json
{ "taskId": 42 }
```

**流程**：

```text
1. 加载任务 + 合同 SLA + 仪器位置
2. 候选工程师 = 在岗 + 技能含 brand/model（或泛技能）+ 未请假
3. 对每个候选打分（见 07-engineer-dispatch.md §3.4）
4. Top3 输出，每条带理由（LLM 组织自然语言）

输出:
{
  "candidates": [
    {
      "engineerId": 1,
      "name": "张工",
      "score": 95,
      "rationale": "品牌匹配 + 距离 5km + 本周负荷 40%",
      "eta": "45 分钟",
      "isOutsourced": false
    },
    ...
  ]
}
```

**Rationale LLM prompt**：

```text
根据打分原始数据，用一句话说明为什么推荐该工程师（30 字内）：
距离: {{distance}}km
技能匹配: {{skillMatch}}%
当前负荷: {{workloadPct}}%
近期客户评分: {{rating}}
```

### 5.5 周期报告 Agent（Periodic Report）

**目标**：为合同生成季/年报告。

**输入**：

```json
{ "contractId": 1, "cycleType": "QUARTERLY", "periodStart": "2026-01-01", "periodEnd": "2026-03-31" }
```

**流程**：

```text
1. 聚合数据
   - 所有 task in period
   - SLA 达成统计
   - 故障分类分布（LLM 对 diagnosis.final_cause 聚类）
   - 配件使用清单
   - 工程师工时
   - 与去年同期对比

2. 按模板章节生成（类似 Task Report）

3. 图表生成（matplotlib）
   - 故障分布饼图
   - 月度成本柱图
   - SLA 达成趋势

4. PDF 渲染
```

**Prompt 模板**（下周期建议章节）：

```text
基于以下本季度服务数据，给出下季度维保建议（150 字左右，政府客户正式语气）：

本季度概况:
- 服务 {{taskCount}} 次（{{repairCount}} 维修 / {{inspectionCount}} 巡检 / {{pmCount}} PM）
- SLA 达成 {{slaPct}}%
- 故障 TOP 原因: {{topFaults}}
- 健康度下降仪器: {{decliningInstruments}}

请给出具体、可执行的建议，重点关注：
1. 需要提前 PM 的仪器
2. 需要备件的品类
3. 需要与客户沟通的风险点
```

### 5.6 NL2SQL Agent

**目标**：老板/后勤用自然语言查报表。

**输入**：

```json
{ "question": "上个月毛利最高的 5 个合同", "userId": 1 }
```

**流程**：

```text
1. 加载当前用户权限，决定可查的表/字段白名单
2. LLM 生成 SQL（基于固定 schema 说明 + 白名单）
3. 静态 SQL 校验（防危险操作：无 SELECT 之外、无 * 通配符、有 LIMIT）
4. 执行（限制超时 10s、结果 < 1000 行）
5. LLM 生成文本摘要 + 前端渲染表格
```

**安全约束**：

- 白名单表：contract / customer / service_task / task_cost_summary / engineer 等只读视图
- 禁用：sys_user / sys_permission / 财务明细（除 BOSS 外）
- 生成的 SQL 必须通过语法树解析器校验

**Prompt 模板**：

```text
你是只读数据查询助手。根据用户问题，生成 MySQL 查询 SQL。

## 可用表（白名单）
{{schema_for_user}}

## 用户问题
{{question}}

## 规则
- 只能 SELECT
- 必须带 LIMIT（默认 100）
- 不能用子查询创建临时表
- 不能用通配符 *，必须显式列出字段

输出格式：
```sql
SELECT ... LIMIT 100;
```
```

## 6. 基础工具服务

### 6.1 OCR（PaddleOCR）

- `/api/tool/ocr/nameplate` 仪器铭牌识别
- `/api/tool/ocr/invoice` 发票识别
- `/api/tool/ocr/receipt` 一般票据

### 6.2 ASR（FunASR）

- `/api/tool/asr/transcribe` 音频转文字
- 支持流式（工程师现场说话实时转）

### 6.3 视觉（Qwen2.5-VL）

- `/api/tool/vision/describe` 图片描述
- `/api/tool/vision/fault-extract` 故障图识别

### 6.4 链接解析

- `/api/tool/link/parse` 见 10-procurement.md

### 6.5 向量服务

- `/api/tool/embed` 单/批量
- `/api/tool/rerank` 跨源 rerank

## 7. 监控与指标

Prometheus 指标：

- `ai_agent_requests_total{agent=}` 调用量
- `ai_agent_latency_seconds{agent=}` 延迟分布
- `ai_agent_errors_total{agent, reason=}`
- `ai_tokens_total{model=}`
- `ai_agent_hit_rate` AI 建议被采纳率

Grafana 看板：每个 Agent 的 QPS、P95、错误率。

## 8. 测试要点

- 每个 Agent 的输入校验
- 降级路径（LLM 挂、向量库挂）
- 权限过滤（NL2SQL）
- Prompt 注入防护（用户输入分隔符过滤）
- 长文本截断
- 并发压测

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
