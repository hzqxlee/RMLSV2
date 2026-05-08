"""AI 服务入口（FastAPI）。供后端调用。"""
from __future__ import annotations

import logging
from typing import List, Optional

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel

from .agents.diagnosis import DiagnosisResult, diagnose
from .agents.intake import IntakeResult, parse_intake
from .agents.report import ReportResult, generate_report
from .config import settings
from .llm import LlmError

logging.basicConfig(
    level=logging.INFO, format="%(asctime)s [%(levelname)s] %(name)s: %(message)s"
)
log = logging.getLogger("rms-ai")

app = FastAPI(title="RMSV2 AI Service", version="0.1.0")


@app.get("/health")
def health():
    # 只报告配置状态,不真打 LLM — 打一次要花 token,且 key 无效时 /health 本身仍可用。
    # 调用方要验证连通性请用 /health/live(下方)。
    return {
        "status": "ok" if settings.llm_api_key else "degraded",
        "provider": settings.llm_provider,
        "model": settings.llm_model,
        "keyHint": settings.masked_key(),
        "keyConfigured": bool(settings.llm_api_key),
    }


@app.get("/health/live")
async def health_live():
    """真实连通性检查:向 LLM 发一个极短请求,验证 API 可达且 key 有效。"""
    from .llm import get_llm
    if not settings.llm_api_key:
        raise HTTPException(status_code=503, detail="LLM_API_KEY 未配置")
    try:
        result = await get_llm().chat(
            [{"role": "user", "content": "ping"}],
            temperature=0.0,
            max_tokens=4,
        )
        return {"status": "ok", "model": result["model"], "latencyMs": result["latency_ms"]}
    except LlmError as e:
        log.warning("health/live llm error: %s", e)
        raise HTTPException(status_code=502, detail=str(e))


class IntakeRequest(BaseModel):
    text: str


class IntakeResponse(BaseModel):
    code: int = 0
    msg: str = "ok"
    data: Optional[IntakeResult] = None


@app.post("/agent/intake", response_model=IntakeResponse)
async def agent_intake(req: IntakeRequest):
    try:
        result = await parse_intake(req.text)
        return IntakeResponse(data=result)
    except LlmError as e:
        log.warning("intake llm error: %s", e)
        raise HTTPException(status_code=502, detail=str(e))
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e))


class DiagnosisRequest(BaseModel):
    brand: str
    model: str
    symptom: str
    history: Optional[str] = None


class DiagnosisResponse(BaseModel):
    code: int = 0
    msg: str = "ok"
    data: Optional[DiagnosisResult] = None


@app.post("/agent/diagnose", response_model=DiagnosisResponse)
async def agent_diagnose(req: DiagnosisRequest):
    try:
        result = await diagnose(
            req.brand, req.model, req.symptom, history=req.history
        )
        return DiagnosisResponse(data=result)
    except LlmError as e:
        log.warning("diagnose llm error: %s", e)
        raise HTTPException(status_code=502, detail=str(e))


class ReportRequest(BaseModel):
    taskInfo: str


class ReportResponse(BaseModel):
    code: int = 0
    msg: str = "ok"
    data: Optional[ReportResult] = None


@app.post("/agent/report/task", response_model=ReportResponse)
async def agent_report(req: ReportRequest):
    try:
        result = await generate_report(req.taskInfo)
        return ReportResponse(data=result)
    except LlmError as e:
        log.warning("report llm error: %s", e)
        raise HTTPException(status_code=502, detail=str(e))
