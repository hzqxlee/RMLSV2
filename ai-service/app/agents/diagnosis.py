"""诊断助手 Agent（当前无 RAG，纯 LLM 推理，后续接入知识库）。"""
from __future__ import annotations

from typing import List, Optional

from pydantic import BaseModel

from ..llm import LlmClient, get_llm

SYSTEM_PROMPT = """你是资深仪器维修工程师，擅长快速诊断实验室分析仪器故障。
根据用户提供的仪器型号和故障现象，给出 TOP3 可能原因、建议排查顺序、预计工时。

严格返回 JSON（无任何解释性文字、无代码块标记）：
{
  "topCauses": [
    { "cause": "原因简述", "confidence": 0.0-1.0, "checkSteps": "具体排查步骤" }
  ],
  "suggestedParts": [ { "name": "建议准备的配件名", "reason": "为什么带" } ],
  "estimatedHours": 数字（小时，可带一位小数）,
  "safetyNotes": "安全注意事项，若无则空字符串"
}

必须有 3 个 topCauses，按置信度降序。
"""


class Cause(BaseModel):
    cause: str
    confidence: float
    checkSteps: str = ""


class PartSuggestion(BaseModel):
    name: str
    reason: str = ""


class DiagnosisResult(BaseModel):
    topCauses: List[Cause]
    suggestedParts: List[PartSuggestion]
    estimatedHours: float
    safetyNotes: str = ""
    tokens: int = 0
    latencyMs: int = 0


async def diagnose(
    brand: str,
    model: str,
    symptom: str,
    *,
    history: Optional[str] = None,
    llm: Optional[LlmClient] = None,
) -> DiagnosisResult:
    llm = llm or get_llm()

    user_content_parts = [f"# 仪器\n品牌: {brand}\n型号: {model}\n\n# 故障现象\n{symptom}"]
    if history:
        user_content_parts.append(f"\n# 该仪器历史维修记录\n{history}")

    messages = [
        {"role": "system", "content": SYSTEM_PROMPT},
        {"role": "user", "content": "\n".join(user_content_parts)},
    ]
    resp = await llm.chat_json(messages)
    parsed = resp["parsed"]

    causes = [
        Cause(
            cause=c.get("cause", ""),
            confidence=float(c.get("confidence", 0)),
            checkSteps=c.get("checkSteps", ""),
        )
        for c in parsed.get("topCauses", [])
    ]
    parts = [
        PartSuggestion(name=p.get("name", ""), reason=p.get("reason", ""))
        for p in parsed.get("suggestedParts", [])
    ]

    return DiagnosisResult(
        topCauses=causes,
        suggestedParts=parts,
        estimatedHours=float(parsed.get("estimatedHours", 0) or 0),
        safetyNotes=parsed.get("safetyNotes", "") or "",
        tokens=int(resp.get("usage", {}).get("total_tokens", 0)),
        latencyMs=int(resp.get("latency_ms", 0)),
    )
