import pytest

from app.agents.diagnosis import diagnose
from app.config import settings

pytestmark = pytest.mark.asyncio


@pytest.mark.skipif(
    not settings.llm_api_key or settings.llm_api_key.startswith("sk-tp-xxxxx"),
    reason="未配置真实 LLM key",
)
async def test_diagnose_gc_err23():
    result = await diagnose(
        brand="Agilent",
        model="HP6890",
        symptom="开机报错 Err 23，点火不成功，FID 检测器无信号",
    )
    assert len(result.topCauses) == 3
    # 置信度应降序
    confs = [c.confidence for c in result.topCauses]
    assert confs == sorted(confs, reverse=True), f"confidences not descending: {confs}"
    assert result.estimatedHours > 0
