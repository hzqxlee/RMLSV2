# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

RMSV2 is an AI-enabled instrument repair/maintenance platform for **government customers** (公有制为主). Three business lines drive the data model:

1. **AMC (包年维保, core)** — in-contract repairs are free; N inspections + 1 preventive-maintenance visit per year; vendor eats parts cost (consumables excepted). Contract + plan + cost accounting is the spine of the system, not the work order.
2. **Repair (按次)** — pay-per-fix for non-contract or out-of-scope work.
3. **Relocation (搬迁)** — project-based instrument moves.

Three-tier architecture, three running services:

| Service | Stack | Port | Entry |
| --- | --- | --- | --- |
| `backend/` | Spring Boot 3 + Java 21 + MyBatis-Plus + Flyway | 8080 | `RmsApplication.java` (`@MapperScan("com.rms.**.mapper")`) |
| `ai-service/` | Python 3.13 + FastAPI + httpx | 8000 | `app/main.py` |
| `admin-web/` | Vue 3 + Vite + Element Plus + Pinia | 5173 | `src/main.js` |

Backend calls ai-service via `ai.gateway.base-url` (default `http://localhost:8000`). Admin-web hits `/api` through Vite proxy → backend :8080, and never talks to ai-service directly (everything goes through the backend gateway).

A secondary `mobile/` directory contains a uni-app (dcloudio) project targeting WeChat/Alipay/etc. mini-programs. It proxies to the staging server by default (port 5174 → `www.cmuzi.com:5173`). This is not the primary development focus — admin-web is the canonical frontend.

Status snapshot and priority ordering: read [DEV_STATUS.md](DEV_STATUS.md) first when resuming work.

## 2026-05-08 Codex Handoff

- Task access now goes through `TaskAccessService`. Engineer identity is `engineer.id`, never `sys_user.id`.
- Task child resources (diagnosis, worklog, acceptance, quotation, cost, checkins, attachments) must verify task access before reading or writing.
- Cost recompute and task parts issue are centralized in `TaskCostService`; approving/rejecting expenses must recompute the task summary.
- Parts/consumables outbound must reference a task. `Warehouse.vue` calls `/cost/task/{taskId}/parts-usage`; `/inventory/out` is only a restricted compatibility wrapper that also requires `taskId`.
- Service plan tasks now write back to the source plan when completed, verified, or cancelled.
- Flyway migrations `V19`-`V23` were made H2/MySQL compatible. Avoid `IF NOT EXISTS` on indexes/add columns and use `TIMESTAMPADD` instead of `DATEADD`.
- Mobile payloads use backend field names `finalCause`, `recurrenceRisk`, `customerSignerName`, and `customerSignerPhone`.

## Common Commands

### Backend (from `backend/`)

**Important: Maven is not installed on this machine — use the wrapper.** On Windows the `./mvnw` shell script is the normal path; if it fails, call the wrapper jar directly:

```bash
./mvnw spring-boot:run      # dev server on :8080 (H2 in-memory, Flyway auto-migrates)
./mvnw test                 # integration tests (66 @Test methods across 7 test classes)
./mvnw test -Dtest=CustomerApiTests                      # one class
./mvnw test -Dtest=CustomerApiTests#listCustomers_returnsSeeded   # one method
./mvnw package              # → target/rms-backend-0.1.0-SNAPSHOT.jar
java -jar target/rms-backend-0.1.0-SNAPSHOT.jar          # run built jar
```

All test classes disable auth (`@TestPropertySource(properties = "app.auth.enabled=false")`) and use a separate H2 database (`jdbc:h2:mem:rmsv2test`). Test context-path is `/` (not `/api`), so paths in `@Test` methods omit the `/api` prefix. Tests that mutate data use `@Transactional` for auto-rollback; tests that assert seed data do not.

Wrapper fallback when `./mvnw` misbehaves (no local Maven required):

```bash
java -classpath .mvn/wrapper/maven-wrapper.jar \
  "-Dmaven.multiModuleProjectDirectory=$(pwd)" \
  org.apache.maven.wrapper.MavenWrapperMain <goals>
```

Dev profile = H2 `jdbc:h2:mem:rmsv2` in `MODE=MySQL`; prod profile = MySQL (env-driven `DB_HOST/PORT/NAME/USER/PASSWORD`). H2 console at <http://localhost:8080/api/h2-console>. Same Flyway scripts work on both — do **not** use MySQL-only syntax (avoid reserved words like `value`; the existing `dict_item.item_value` column is the precedent).

### AI Service (from `ai-service/`)

```bash
python -m venv .venv && .venv/Scripts/activate           # Windows
pip install -r requirements.txt
cp .env.example .env                                     # fill LLM_API_KEY
.venv/Scripts/python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
pytest                                                   # all tests
pytest tests/test_config.py                              # one file
pytest tests/test_intake_live.py::test_name              # one test (live LLM tests auto-skip without key)
```

### Admin Web (from `admin-web/`)

```bash
npm install
npm run dev                 # Vite :5173, proxies /api → :8080
npm test                    # vitest (jsdom env, non-watch)
npm run build               # → dist/
```

### Clearing stuck ports

```bash
for port in 8080 8000 5173; do
  for pid in $(netstat -ano | grep LISTENING | grep ":$port " | awk '{print $NF}' | sort -u); do
    taskkill //F //PID $pid
  done
done
```

### Production deploy (from `deploy/`)

Requires `backend/target/*.jar` to exist first. Docker is **not** installed on the dev machine — compose is a deliverable, not a local dev path.

```bash
docker compose up -d        # MySQL + Redis + MinIO + backend + admin-web (nginx)
```

### Staging deploy (from repo root)

Pushes code to `ubuntu@www.cmuzi.com:8022` via tar-over-ssh (no rsync on Windows). Snapshots H2 DB on backend deploys (7-copy retention), runs HTTP smoke test.

```bash
deploy/sync-to-cmuzi.sh              # push all, rebuild everything
deploy/sync-to-cmuzi.sh back         # backend only
deploy/sync-to-cmuzi.sh front        # admin-web + reload nginx
deploy/sync-to-cmuzi.sh ai           # ai-service only
deploy/sync-to-cmuzi.sh --no-push X  # skip code push, just rebuild
deploy/sync-to-cmuzi.sh --no-backup  # skip DB snapshot
```

## Architecture

### Backend package map (`com.rms.*`)

Each domain package follows the same `controller/ service/ mapper/ entity/ dto/` layout. MyBatis-Plus `@MapperScan("com.rms.**.mapper")` picks all mappers up — a new domain must put mappers under that path.

| Package | Role |
| --- | --- |
| `common` | `R<T>`, `PageResult<T>`, `BizException`, `GlobalExceptionHandler`, `MybatisPlusConfig` |
| `customer` | Customer + site + contact |
| `instrument` | Instrument archive + instrument_model master data |
| `contract` | Contract (AMC / REPAIR / RELOCATION) with parameterized SLA/inspection/consumables — **not hardcoded** |
| `task` | Service task — the state machine core (see below) |
| `engineer` | Engineer master; externals carried as `is_outsourced` flag, not a separate role |
| `plan` | Service plan (inspection/PM) + calendar endpoint + auto-generation engine |
| `inventory` | parts + inventory_tx in/out ledger |
| `procurement` | 3-level approval: apply (engineer) → review (staff) → approve (boss) → purchase → receive |
| `cost` | timesheet + expense + parts_usage + auto-rolled cost_summary |
| `finance` | invoice + payment + A/R aggregation |
| `report` | task_report (AI-drafted) |
| `knowledge` | doc CRUD + featured list (RAG not wired) |
| `admin` | dict + sys_param + audit_log + notification |
| `ai` | `AiGatewayClient` + `AiController` — forwards to ai-service via RestTemplate |
| `amc` | AMC-customer aggregate endpoints (contract health, cost ledger, per-instrument/engineer allocation, monthly trends) |
| `auth` | JWT login + `JwtFilter` + `RoleCheckInterceptor` + `@RequireRole`; `AuthContext` exposes `UserPrincipal` via request attribute |
| `coverage` | Contract/instrument coverage queries (what's covered by which AMC, gaps, expiry) |
| `external` | Enterprise-info lookup with `EnterpriseCache` / `EnterpriseCacheStore` (private-deployment friendly) |
| `stats` | Cross-domain dashboard rollups (customer/contract/instrument/engineer counts, etc.) surfaced on the admin home |

### Service task state machine

11 states, driven through `POST /api/tasks/{id}/transition` with `{ toStatus }`. Core flow:

`NEW → DISPATCHED → EN_ROUTE → ONSITE → DIAGNOSED → QUOTING → REPAIRING → DONE → VERIFIED → CLOSED` (+ `CANCELLED` side-exit)

`POST /api/tasks/{id}/dispatch` with `{ engineerId }` is the transition into `DISPATCHED`. A task can have multiple engineers via `task_engineer` (many-to-many) — cost rollup assumes this. `source` tracks origin (AI intake, customer scan, staff entry).

### API + response conventions (do not break these)

- All endpoints mounted at `/api/{resource}` — `server.servlet.context-path: /api` is applied globally; controllers use `@RequestMapping("/resource")` without the `/api` prefix.
- Response wrapper is **always** `com.rms.common.R`: `{ code: 0, msg: "ok", data: ... }`. Non-zero `code` → frontend interceptor pops `ElMessage.error`. Throw `BizException.of(code, msg)` for domain errors; `GlobalExceptionHandler` converts it to `R.fail` with HTTP 200.
- Pagination: `?page=1&size=20` → `PageResult<T> { total, list }`. Defaults are `page=1 size=20`.
- Status fields are `VARCHAR(20)` English enum constants (`NEW`, `PENDING`, `ACTIVE`, …) — never Chinese, never integers.
- Times: DB `DATETIME` / `DATE`, wire format ISO 8601 with `+08:00`, MyBatis-Plus maps snake_case columns to camelCase (`map-underscore-to-camel-case: true`).
- `admin-web/src/api/http.js` is the single axios instance — it unwraps `res.data.data` on success and surfaces `msg` on error. Every view imports this; no generated client, no per-view axios.

### Database / Flyway (`backend/src/main/resources/db/migration/`)

Single migration set for both H2 dev and MySQL prod. `V1`–`V5` set up the base schema (users/customers/instruments/contracts, tasks/plans, inventory/procurement/cost, finance/report/knowledge/admin); `V6`–`V16`+ are incremental fixes and feature migrations (enterprise cache, contract template, party-B params, engineer↔user link, warranty months, seed-password fix, missing indexes, foreign keys, etc.). `ls backend/src/main/resources/db/migration/` for the authoritative list — seed users remain `boss / staff1 / eng1` password `123456` (post-V10 hash).

When adding a migration, use the next `V{n}__...sql` number and stay inside the H2-compatible MySQL subset (no reserved words like `value`, no MySQL-only syntax).

### AI service

FastAPI app exposing:

- `POST /agent/intake` — natural-language fault text → structured ticket fields
- `POST /agent/diagnose` — `{ brand, model, symptom, history? }` → TOP-3 probable causes
- `GET /health` — reports provider/model + masked key

`app/llm.py` holds an **OpenAI-compatible** `LlmClient` (`/chat/completions`, bearer auth, `response_format: { type: "json_object" }` available via `chat_json`). It is cloud-or-local transparent — switching providers is an `.env` edit only (`LLM_PROVIDER`, `LLM_BASE_URL`, `LLM_API_KEY`, `LLM_MODEL`), not a code change. Current default in `.env.example`: Tencent LKE (`hunyuan-2.0-instruct` @ `https://api.lkeap.cloud.tencent.com/plan/v3`). Note: `config.py` hardcodes a different default model (`deepseek-v3` with `/v1` path) — the `.env` file always wins at runtime, but be aware of this divergence. Production plan is fully private: **local Qwen2.5-32B via vLLM**, with the same OpenAI-compatible API — do not write code that assumes network egress or vendor-specific endpoints. Agent prompts live only in `ai-service/app/agents/*.py`.

### Admin-web layout

- `src/main.js` — registers Pinia, router, Element Plus, and **globally registers every icon from `@element-plus/icons-vue`**. Use icons as components directly (e.g. `<el-icon><Calendar /></el-icon>`) with no local import.
- `src/router/index.js` — hash history, single file, every view lazy-loaded. Adding a route = adding one line here.
- `src/App.vue` — global layout **and** the design-token stylesheet (see UI rules below).
- `src/views/*.vue` — one file per menu entry; list pages pair with a `*Detail.vue` sibling.
- `src/api/http.js` — the only axios instance; views call `http.get/post` directly, no per-domain client modules.
- `src/constants/status.js` — centralized enum→Chinese label + tag color mappings (task 11 states, contract, invoice, purchase, plan, doc type, role). New views should import from here; older views may still have inline maps.
- `src/stores/auth.js` — the only Pinia store (JWT + user info); no per-domain stores.

### UI rules (user-enforced, do not regress)

All pages must match the AMC-customer page visually. The user invested significant effort getting here; breaking these rules will be caught.

- **Design tokens** (`--rms-font-xs/sm/base/md/lg/xl/display` = 11/12/13/14/16/20/24 px) are defined in `App.vue`. Never hardcode `font-size` in a view.
- **KPI cards**: fixed **100px** tall, `.kpi-label` + `.kpi-value` (24px `tabular-nums`) + `.kpi-sub` (min 14px placeholder so cards stay equal-height across rows).
- **Tables**: `th` 44px, `td` 52px (small tables 48px), `vertical-align: middle`. Clickable rows need both `class="el-table--clickable"` AND `@row-click` — omitting the class drops hover feedback. Stop-propagation on row action buttons.
- **Menu icons**: official `@element-plus/icons-vue` only, 16px, 8px gap from label. Do not mix emoji.
- **Colors**: use Element Plus semantic types (`success` / `warning` / `danger` / `info` / `primary`) — no custom hex in views.
- **Standard page skeleton**: `<h2>Title <el-tag size="small">sub</el-tag></h2>` → KPI row (`el-row :gutter="16" class="kpi-row"`) → main `<el-card>` with `.page-toolbar` + table. Copy from `AmcCustomers.vue` when starting a new page.
- **Status/enum → Chinese label**: keep a `const statusLabel = {...}` map at the top of the view. Don't hardcode inline.

### Roles and access

Three internal roles only: `BOSS` / `STAFF` / `ENGINEER`. `CUSTOMER` is a mini-program identity, not an internal role. External engineers are `ENGINEER + is_outsourced=true`, not a separate role.

Auth **is** wired: `POST /api/auth/login` returns a JWT, `JwtFilter` validates `Authorization: Bearer <token>` on every request (whitelist: `/auth/login`, `/h2-console/**`), `RoleCheckInterceptor` enforces `@RequireRole(Roles.BOSS, …)` on handlers, and `AuthContext.currentUser()` pulls the `UserPrincipal` out of request attributes. The filter can be disabled via `app.auth.enabled=false` (useful for tests), but production code should assume it is on.

Data-isolation rules: engineer sees only tasks where `primary_engineer_id = me OR task_engineer.engineer_id = me`, with `me` resolved as `engineer.id`. `TaskAccessService` enforces this for task detail and child resources; new task-related endpoints must call it. Customer access remains scoped by `customer_id` wherever customer-facing endpoints are added.

### Cost-accounting invariant

Every task cost must be decomposable to: labor (own-rate vs outsourced-rate), parts (contract-covered vs customer-paid), consumables, travel, outsourcing fees, misc. Parts/consumables out-of-warehouse must always reference a task — nothing "floats" without a task link. `TaskCostService.addPartsUsage` is the canonical path for task parts issue, stock deduction, inventory flow, and cost recompute. The rollup path `task cost → contract cost → customer cost → engineer utilization → margin` is the user's explicit business requirement; don't shortcut it when adding new cost sources.

## Working conventions

- **Docs are the source of truth.** When adding a field/status/rule, update the relevant spec in `docs/modules/` (15 module specs indexed in `00-index.md`). The `prototype/index.html` is a single-file interactive HTML prototype for visual reference. When the prototype and the module doc disagree, the module doc wins.
- **Backend package = domain.** Don't scatter controllers/services across packages; keep each domain self-contained, use `common.*` for truly shared concerns only.
- **Use `AuthContext`, don't invent your own.** The "current user" is always `AuthContext.currentUser()` (populated by `JwtFilter`). Don't read headers directly, don't pass userId as a method parameter through every layer, don't fabricate a mock principal in new code.
- **Private-deployment mindset.** No cloud SaaS SDKs, no third-party CDNs, no features that require egress. AI provider is swappable via `.env`; anything you add must remain deployable inside a customer intranet.
