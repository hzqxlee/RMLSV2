"""报修录入 Agent：把自然语言/语音转写/客户描述变成结构化工单字段。"""
from __future__ import annotations

from typing import Any, Dict, Optional

from pydantic import BaseModel

from ..llm import LlmClient, get_llm

SYSTEM_PROMPT = """你是仪器维修服务公司的报修录入助手。
从客户的自然语言描述中抽取结构化字段，用于自动创建维修工单。

请严格返回如下 JSON（不要任何解释文字、不要代码块标记）：
{
  "brand": "品牌，如 Agilent / Shimadzu / 未知",
  "model": "型号，如 HP6890 / 未知",
  "faultDesc": "故障现象完整描述（保留关键词和报错码）",
  "errorCode": "报错代码，如 Err 23 / 若无则空字符串",
  "priority": "NORMAL | URGENT | CRITICAL，基于客户语气判断",
  "expectedTime": "客户期望处理时间，如 尽快 / 今天下午 / 明天 / 未提及",
  "needFollowUp": true/false,
  "followUpQuestions": ["若信息不足，列出需要向客户补充询问的问题，最多 3 条"]
}

规则：
- 若客户描述信息不足，needFollowUp=true，列出关键缺失信息作为补问
- 所有字段必须存在，不确定填"未知"或空字符串
- priority 判断依据：有"着急/紧急/明天必须/影响生产"等→URGENT；"重大事故/停摆"→CRITICAL；否则 NORMAL
"""


class IntakeResult(BaseModel):
    brand: str = "未知"
    model: str = "未知"
    faultDesc: str = ""
    errorCode: str = ""
    priority: str = "NORMAL"
    expectedTime: str = "未提及"
    needFollowUp: bool = False
    followUpQuestions: list[str] = []

    # 元信息
    rawLlmContent: str = ""
    tokens: int = 0
    latencyMs: int = 0


async def parse_intake(text: str, *, llm: Optional[LlmClient] = None) -> IntakeResult:
    if not text or not text.strip():
        raise ValueError("text 不能为空")

    llm = llm or get_llm()
    messages = [
        {"role": "system", "content": SYSTEM_PROMPT},
        {"role": "user", "content": text.strip()},
    ]
    resp = await llm.chat_json(messages)
    parsed: Dict[str, Any] = resp["parsed"]

    return IntakeResult(
        brand=parsed.get("brand", "未知"),
        model=parsed.get("model", "未知"),
        faultDesc=parsed.get("faultDesc", ""),
        errorCode=parsed.get("errorCode", "") or "",
        priority=parsed.get("priority", "NORMAL"),
        expectedTime=parsed.get("expectedTime", "未提及"),
        needFollowUp=bool(parsed.get("needFollowUp", False)),
        followUpQuestions=list(parsed.get("followUpQuestions", []) or []),
        rawLlmContent=resp["content"],
        tokens=int(resp.get("usage", {}).get("total_tokens", 0)),
        latencyMs=int(resp.get("latency_ms", 0)),
    )
