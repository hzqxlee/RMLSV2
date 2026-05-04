import os
from dotenv import load_dotenv

load_dotenv()


class Settings:
    llm_provider: str = os.getenv("LLM_PROVIDER", "cloud")
    llm_base_url: str = os.getenv("LLM_BASE_URL", "https://api.lkeap.cloud.tencent.com/v1")
    llm_api_key: str = os.getenv("LLM_API_KEY", "")
    llm_model: str = os.getenv("LLM_MODEL", "deepseek-v3")
    llm_timeout: int = int(os.getenv("LLM_TIMEOUT_SECONDS", "60"))
    port: int = int(os.getenv("AI_SERVICE_PORT", "8000"))

    def masked_key(self) -> str:
        k = self.llm_api_key
        if len(k) < 10:
            return "***"
        return k[:6] + "***" + k[-4:]


settings = Settings()
