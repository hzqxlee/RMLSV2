"""真实调用云端 LLM 的集成测试。若无 key 配置自动跳过。"""
import pytest

from app.agents.intake import parse_intake
from app.config import settings

pytestmark = pytest.mark.asyncio


@pytest.mark.skipif(
    not settings.llm_api_key or settings.llm_api_key.startswith("sk-tp-xxxxx"),
    reason="未配置真实 LLM key",
)
async def test_intake_parses_real_case():
    text = "省质检院的那台 Agilent HP6890 气相色谱仪开机报 Err 23，点火不成功，下午工程师过来看看"
    result = await parse_intake(text)
    assert result.brand.lower().startswith("agilent") or "agilent" in result.brand.lower()
    assert "6890" in result.model
    assert result.errorCode  # 应识别出 Err 23
    assert result.faultDesc
    assert result.priority in ("NORMAL", "URGENT", "CRITICAL")


@pytest.mark.skipif(
    not settings.llm_api_key or settings.llm_api_key.startswith("sk-tp-xxxxx"),
    reason="未配置真实 LLM key",
)
async def test_intake_urgent_signal():
    text = "实验室生产停了，这台液相色谱泵完全压力上不来，今天必须搞定！"
    result = await parse_intake(text)
    assert result.priority in ("URGENT", "CRITICAL"), f"预期紧急，实际 {result.priority}"
