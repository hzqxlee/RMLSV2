from app.config import settings


def test_settings_loaded():
    assert settings.llm_base_url
    assert settings.llm_model
    # key 可能没配置（测试环境），但 key_masked 必须不崩
    masked = settings.masked_key()
    assert isinstance(masked, str)


def test_key_masked_hides_middle():
    if settings.llm_api_key and len(settings.llm_api_key) >= 10:
        masked = settings.masked_key()
        assert "***" in masked
        assert settings.llm_api_key not in masked
