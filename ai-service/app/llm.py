"""LLM 客户端抽象。当前仅 OpenAI-compatible 云实现；本地部署时新增 LocalLlmClient。"""
from __future__ import annotations

import json
import logging
import time
from typing import Any, Dict, List, Optional

import httpx

from .config import settings

log = logging.getLogger(__name__)


class LlmError(Exception):
    pass


class LlmClient:
    """OpenAI-compatible LLM 客户端，既用于腾讯 LKE AP，也用于后续本地 vLLM。"""

    def __init__(
        self,
        base_url: Optional[str] = None,
        api_key: Optional[str] = None,
        model: Optional[str] = None,
        timeout: Optional[int] = None,
    ):
        self.base_url = (base_url or settings.llm_base_url).rstrip("/")
        self.api_key = api_key or settings.llm_api_key
        self.model = model or settings.llm_model
        self.timeout = timeout or settings.llm_timeout

    async def chat(
        self,
        messages: List[Dict[str, str]],
        *,
        temperature: float = 0.2,
        max_tokens: int = 2048,
        response_format_json: bool = False,
    ) -> Dict[str, Any]:
        url = f"{self.base_url}/chat/completions"
        payload: Dict[str, Any] = {
            "model": self.model,
            "messages": messages,
            "temperature": temperature,
            "max_tokens": max_tokens,
        }
        if response_format_json:
            payload["response_format"] = {"type": "json_object"}

        headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json",
        }

        if not self.api_key:
            raise LlmError("LLM_API_KEY 未配置，请在 .env 或环境变量中设置后再试")

        # 5xx / 网络抖动最多重试 2 次（指数退避 0.5s → 1s）；4xx 不重试直接报错。
        started = time.time()
        last_err: Optional[Exception] = None
        resp = None
        backoff = 0.5
        async with httpx.AsyncClient(timeout=self.timeout) as client:
            for attempt in range(3):
                try:
                    resp = await client.post(url, json=payload, headers=headers)
                except httpx.HTTPError as e:
                    last_err = e
                    if attempt == 2:
                        raise LlmError(f"网络异常(已重试 2 次): {e}") from e
                    log.warning("LLM network error, retrying in %.1fs: %s", backoff, e)
                    import asyncio
                    await asyncio.sleep(backoff)
                    backoff *= 2
                    continue
                if resp.status_code < 500:
                    break
                if attempt == 2:
                    break
                log.warning(
                    "LLM HTTP %s, retrying in %.1fs (attempt %s/3)",
                    resp.status_code, backoff, attempt + 1,
                )
                import asyncio
                await asyncio.sleep(backoff)
                backoff *= 2

        latency_ms = int((time.time() - started) * 1000)
        if resp is None:
            raise LlmError(f"LLM 调用失败: {last_err}")

        if resp.status_code >= 400:
            raise LlmError(
                f"LLM HTTP {resp.status_code}: {resp.text[:500]}"
            )

        data = resp.json()
        content = data["choices"][0]["message"]["content"]
        usage = data.get("usage", {})
        log.info(
            "LLM call ok: model=%s tokens=%s latency_ms=%s",
            self.model,
            usage.get("total_tokens"),
            latency_ms,
        )
        return {
            "content": content,
            "usage": usage,
            "latency_ms": latency_ms,
            "model": self.model,
        }

    async def chat_json(
        self,
        messages: List[Dict[str, str]],
        *,
        temperature: float = 0.2,
    ) -> Dict[str, Any]:
        """要求模型返回 JSON 并做健壮解析（去除 ```json 包裹等）。"""
        result = await self.chat(
            messages, temperature=temperature, response_format_json=True
        )
        raw = result["content"].strip()

        if raw.startswith("```"):
            lines = raw.splitlines()
            if lines[0].startswith("```"):
                lines = lines[1:]
            if lines and lines[-1].startswith("```"):
                lines = lines[:-1]
            raw = "\n".join(lines).strip()

        try:
            parsed = json.loads(raw)
        except json.JSONDecodeError as e:
            raise LlmError(f"模型返回非 JSON: {raw[:300]}") from e

        result["parsed"] = parsed
        return result


_client: Optional[LlmClient] = None


def get_llm() -> LlmClient:
    global _client
    if _client is None:
        _client = LlmClient()
    return _client
