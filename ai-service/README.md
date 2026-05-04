# AI Service

基于 FastAPI 的 AI 微服务，对外提供 Agent 级能力。

## 初始化

```bash
cd ai-service
python -m venv .venv
.venv/Scripts/activate  # Windows
# source .venv/bin/activate  # Linux/Mac

pip install -r requirements.txt
cp .env.example .env   # 然后填入真实 key
```

## 启动

```bash
uvicorn app.main:app --reload --port 8000
```

- 健康检查：`GET http://localhost:8000/health`
- 报修解析：`POST /agent/intake  { "text": "..." }`
- 故障诊断：`POST /agent/diagnose  { "brand": "...", "model": "...", "symptom": "..." }`

## 测试

```bash
pytest                       # 全部
pytest tests/test_config.py  # 仅配置校验
```

调用真实云端 API 的测试在 `test_*_live.py`，若 `.env` 未配置 key 会自动跳过。

## 切换到本地模型

编辑 `.env`：

```env
LLM_PROVIDER=local
LLM_BASE_URL=http://localhost:8000/v1  # vLLM 本地服务
LLM_MODEL=qwen2.5-32b-instruct
```

接口不变，业务代码无需修改。
