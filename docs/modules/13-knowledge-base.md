# 13 · 知识库

## 1. 概述

**目标**：为诊断 Agent 和工程师查询提供的统一知识底座。三类知识源 + 向量检索 + RAG。

**三类知识源**：

1. **厂商手册**（MANUAL）：PDF 切片、结构化或半结构化
2. **历史案例**（CASE）：关闭任务自动沉淀
3. **专家经验卡**（EXPERT）：老工程师手动录入，高权重

附加 SOP 文档（内部规范）也进 knowledge_doc，用 type=SOP。

## 2. 数据模型

### 2.1 `knowledge_doc` 知识文档

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| doc_type | S(20) | 是 | `MANUAL`/`CASE`/`EXPERT`/`SOP` |
| title | S(300) | 是 | |
| brand | S(100) | 否 | 所属品牌（可全局） |
| model | S(100) | 否 | 所属型号 |
| model_master_id | BI FK | 否 | 关联 instrument_model |
| category | S(50) | 否 | 色谱/光谱/质谱/... |
| fault_tags | JSON | 否 | 故障标签 `["点火故障", "Err 23"]` |
| content | LT | 是 | 纯文本正文（用于检索、展示） |
| summary | S(1000) | 否 | AI 生成的摘要 |
| file_url | S(500) | 否 | 原始文件（手册 PDF、照片集） |
| source_task_id | BI FK | 否 | CASE 类型来源 |
| source_engineer_id | BI FK | 否 | EXPERT 类型来源 |
| quality_score | I | 是 | 0-100，默认 50 |
| is_featured | TI | 是 | 精选，权重 +，默认 0 |
| verified_by | BI | 否 | 审核人 |
| verified_at | DT | 否 | |
| usage_count | I | 是 | 被检索命中次数，默认 0 |
| hit_rate | DEC(5,2) | 否 | AI 建议被工程师采纳率 |
| indexed | TI | 是 | 是否已入向量库 |
| status | TI | 是 | 1=启用 0=归档 |
| created_at | DT | 是 | |
| updated_at | DT | 是 | |

**索引**：`idx_type_brand_model (doc_type, brand, model)`、`idx_model_master`、`FULLTEXT (content)`。

### 2.2 `knowledge_chunk` 切片（向量化的最小单元）

手册切片后每段单独存。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| doc_id | BI FK | |
| chunk_index | I | 在原文档中顺序 |
| text | T | 切片文字 |
| page | I | 若手册 PDF，页码 |
| heading | S(300) | 所属章节标题 |
| token_count | I | |
| milvus_id | S(100) | 向量库主键 |
| indexed_at | DT | |

### 2.3 Milvus 向量集合

```text
collection: knowledge_v1
  schema:
    - id: VARCHAR (= knowledge_chunk.milvus_id)
    - doc_id: INT64
    - chunk_id: INT64
    - doc_type: VARCHAR(20)
    - brand: VARCHAR(100)
    - model: VARCHAR(100)
    - quality_score: INT
    - is_featured: INT
    - embedding: FLOAT_VECTOR(1024)   # bge-large-zh-v1.5 输出维度
  index: IVF_FLAT / HNSW
  metric: COSINE
```

### 2.4 `ai_feedback` AI 建议反馈

| id | source_agent | source_doc_ids[] | user_id | feedback | created_at |

记录工程师对 AI 检索结果的采纳/反馈，用于调整 quality_score。

## 3. 业务规则

### 3.1 手册入库

STAFF 或老师傅：

1. 上传 PDF/DOCX
2. 后端提取文本（PyMuPDF 或 pdfplumber）
3. 按章节 + 固定长度切片（目标 ~500 token，保章节边界）
4. 每片写 knowledge_chunk，调用 bge-large-zh 编码 → Milvus 插入
5. 设置 brand/model/category
6. indexed=1

### 3.2 案例自动沉淀（关键流程）

触发：service_task.status 变为 CLOSED

```pseudo
function onTaskClosed(task):
    if task.rating is not null and task.rating < 3: return  // 不入库差评
    if task.task_type not in (REPAIR, PM): return  // 只沉淀维修和 PM

    doc = {
      doc_type: 'CASE',
      title: f"{brand} {model} - {fault_summary}",
      brand, model, model_master_id, category,
      fault_tags: extract_tags(diagnosis),
      content: build_case_text(task),  // 格式化成"现象+诊断+处理+配件"
      summary: summarize_case(task),   // LLM 摘要
      source_task_id: task.id,
      quality_score: compute_initial_score(task),  // 50-80
      indexed: 0
    }
    insert knowledge_doc
    enqueue index_task  // 异步切片 + 向量化

function compute_initial_score(task):
    base = 50
    if task.rating == 5: base += 15
    if task.rating == 4: base += 8
    if task.verified_at: base += 5
    if task.diagnosis.ai_used: base += 0  // 别让 AI 自身结果循环强化
    return min(100, base)

function build_case_text(task):
    return f"""
        ## 仪器
        {task.instrument.brand} {task.instrument.model}

        ## 故障现象
        {task.fault_desc}
        {task.diagnosis.symptom}

        ## 诊断结论
        {task.diagnosis.final_cause}

        ## 处理方案
        {task.diagnosis.solution}

        ## 更换配件
        {format_parts_list(task.parts_usage)}

        ## 实际工时
        {task.total_hours}h
    """
```

### 3.3 案例去重

相同 (brand, model, fault_tags 主标签) 的 CASE 保留：

- 最新的 1 条（更新）
- `is_featured=1` 的全部保留
- `quality_score >= 80` 的全部保留
- 其余仅保留最近 6 条

定期清理 Job（每周）。

### 3.4 专家经验卡

工程师/老师傅 UI 录入：

- 选品牌、型号（可全局）
- 故障标签
- 详细描述（支持富文本）
- 图片
- 默认 `quality_score=75`，`is_featured` 由 BOSS 批准

### 3.5 客户数据脱敏

案例沉淀时：

- customer.name 替换为 customer.industry + customer.region_name（如"广东省质检院" → "广东省 质检行业"）
- 具体联系人/电话全部剔除
- 照片不做脱敏（照片本身不含客户标识，必要时 OCR 涂抹）

### 3.6 RAG 检索

Agent 检索时（详见 14-ai-agents.md）：

```pseudo
function retrieve(query, instrument, top_k=12):
    // 1. 嵌入 query
    q_vec = bge.embed(query)

    // 2. Milvus 向量搜索，加过滤
    filter = f"brand=='{instrument.brand}' AND (model=='{instrument.model}' OR model=='')"
    hits = milvus.search(q_vec, filter=filter, top_k=top_k * 3)

    // 3. 二次加权（is_featured, quality_score, doc_type 权重）
    scored = []
    for h in hits:
        w = h.score
        if h.is_featured: w *= 1.5
        w *= 0.7 + (h.quality_score / 100) * 0.3
        if h.doc_type == 'EXPERT': w *= 1.3
        if h.doc_type == 'CASE': w *= 1.1
        // MANUAL 不 boost 但不降
        scored.append((h, w))

    // 4. 取 top_k 后回表 knowledge_doc/knowledge_chunk 组装
    return sorted(scored)[:top_k]
```

### 3.7 质量打分更新

当 Agent 返回的建议被工程师采纳：

- `usage_count += 1`
- `hit_rate` 重新计算（采纳次数 / usage_count）
- 定期批处理：`quality_score = base + hit_rate * 20`（高命中率抬分）

## 4. API 契约

### 4.1 文档

- `GET /api/knowledge/docs?type=&brand=&model=&tag=&keyword=&page=`
- `GET /api/knowledge/docs/{id}`
- `POST /api/knowledge/docs` 创建（EXPERT 类型）
- `PUT /api/knowledge/docs/{id}`
- `POST /api/knowledge/docs/{id}/feature` 标精选（BOSS）
- `POST /api/knowledge/docs/{id}/archive`
- `POST /api/knowledge/docs/{id}/reindex` 重新切片+向量化

### 4.2 手册上传

- `POST /api/knowledge/manuals/upload` multipart
  - 参数：brand, model, modelMasterId
  - 后端异步切片入库，返回 docId + 进度查询 token
- `GET /api/knowledge/index-progress?token=`

### 4.3 检索（Agent 内部使用）

- `POST /api/knowledge/search` Body `{ query, instrumentId?, topK? }`
  - 返回：chunks[] + 关联 doc 摘要

### 4.4 工程师端知识问答

- `POST /api/assistant/knowledge-chat` Body `{ message, sessionId?, instrumentId? }`
  - 使用诊断 Agent 能力但上下文设为"工程师查询"
  - 返回：markdown 答案 + 来源引用

### 4.5 案例回流

- 案例沉淀为内部事件驱动，不暴露 API
- 但提供 `POST /api/knowledge/case/sync-from-task` 供手动触发（BOSS）

## 5. 前端交互

### 5.1 知识库后台

- 列表：类型、品牌、型号、故障标签、精选、质量分、使用次数、操作
- 详情：查看内容 + 编辑 + 引用的任务链接
- 上传手册向导

### 5.2 工程师 App 知识问答

- 聊天式：[我问] [AI 答 + 来源]
- 长按来源可跳转到原文档
- 支持按仪器过滤（"只看 HP6890"）

### 5.3 仪器管理"型号主数据"Tab

- 每行显示该型号的 case 数量和手册状态
- 点击跳转到筛选好的知识库列表

## 6. 边界与异常

1. **向量库宕机**：降级走 MySQL FULLTEXT 检索
2. **切片过大**：超 2000 token 的切片再次细拆
3. **手册 PDF 扫描版**（非文字 PDF）：走 OCR 再入库
4. **多语言**：中英混合手册可用，默认中文优先
5. **案例泄露**：脱敏后仍怀疑可识别客户 → 工程师可标"禁入向量库"
6. **存储成本**：向量库规模控制，定期归档低质量 CASE

## 7. AI 集成点

### 7.1 摘要生成

输入：案例全文
输出：<200 字摘要

### 7.2 标签抽取

输入：诊断文字
输出：故障标签数组

### 7.3 去重聚类

LLM 判断两条 CASE 是否同类（基于故障现象+处理），用于 §3.3。

## 8. 测试要点

- 手册切片边界（章节跨页）
- 向量检索 filter 命中
- 加权算法合理性
- 案例脱敏
- 去重保留规则
- 降级路径（Milvus 不可用）
- 大量手册的入库并发

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
