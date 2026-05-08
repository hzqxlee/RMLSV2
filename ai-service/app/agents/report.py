"""维修报告 Agent — 根据任务上下文生成结构化 Markdown 维修报告。"""
from __future__ import annotations

from typing import Optional

from pydantic import BaseModel

from ..llm import LlmClient, get_llm

SYSTEM_PROMPT = """你是资深仪器维修报告撰写专家。根据提供的任务信息（故障、诊断、成本、配件、照片描述），生成一份结构化的维修报告。

严格返回 JSON（无任何解释性文字、无代码块标记）：
{
  "title": "报告标题",
  "sections": [
    { "heading": "一、概述", "content": "..." },
    { "heading": "二、故障分析", "content": "..." },
    { "heading": "三、处理过程", "content": "..." },
    { "heading": "四、测试结果", "content": "..." },
    { "heading": "五、建议", "content": "..." }
  ],
  "summary": "一句话摘要"
}

要求：
- 概述：仪器基本信息、故障现象、维修日期
- 故障分析：根因分析、诊断逻辑
- 处理过程：维修步骤、更换配件、工时
- 测试结果：修复后验证情况
- 建议：后续维护建议、预防措施
- 语言专业、简洁、适合政府客户阅读
"""


class ReportSection(BaseModel):
    heading: str
    content: str


class ReportResult(BaseModel):
    title: str
    sections: list[ReportSection]
    summary: str = ""
    tokens: int = 0
    latencyMs: int = 0


async def generate_report(
    task_info: str,
    *,
    llm: Optional[LlmClient] = None,
) -> ReportResult:
    llm = llm or get_llm()

    messages = [
        {"role": "system", "content": SYSTEM_PROMPT},
        {"role": "user", "content": task_info},
    ]
    resp = await llm.chat_json(messages)
    parsed = resp["parsed"]

    sections = [
        ReportSection(heading=s.get("heading", ""), content=s.get("content", ""))
        for s in parsed.get("sections", [])
    ]

    return ReportResult(
        title=parsed.get("title", "维修报告"),
        sections=sections,
        summary=parsed.get("summary", ""),
        tokens=int(resp.get("usage", {}).get("total_tokens", 0)),
        latencyMs=int(resp.get("latency_ms", 0)),
    )
