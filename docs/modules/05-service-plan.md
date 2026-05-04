# 05 · 服务计划引擎

## 1. 概述

**目标**：合同激活后，自动生成全年巡检 / PM 计划，支撑 AMC 业务的"主动服务"。

**核心价值**：一个后勤能管数百份合同的日常排程，核心靠引擎自动铺排 + AI 合并建议。

## 2. 数据模型

### 2.1 `service_plan` 服务计划

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| contract_id | BI FK | 是 | |
| instrument_id | BI FK | 是 | |
| plan_type | S(20) | 是 | `INSPECTION`/`PM` |
| sequence_in_year | I | 是 | 本年度该仪器该类型第几次（1-based） |
| planned_date | D | 是 | 计划日期 |
| plan_window_days | I | 否 | 允许浮动天数，默认 ±7 天 |
| status | S(20) | 是 | 枚举：`PENDING`/`SCHEDULED`/`DONE`/`SKIPPED`/`CANCELLED` |
| task_id | BI FK | 否 | 生成任务后回写 |
| scheduled_engineer_id | BI | 否 | 预派工程师 |
| preferred_period | S(20) | 否 | `AM`/`PM`/`FULL` |
| notes | T | 否 | |
| generated_at | DT | 是 | 计划条目生成时间 |
| scheduled_at | DT | 否 | 转为任务时间 |
| completed_at | DT | 否 | 任务关闭时间 |
| skip_reason | S(200) | 否 | 跳过原因 |

**索引**：`idx_contract`、`idx_instrument`、`idx_planned (planned_date, status)`、`idx_engineer (scheduled_engineer_id, planned_date)`。

### 2.2 `service_plan_merge` 合并路线

用于多计划合并为一次上门的关系：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| merge_group_id | S(40) | UUID，同组的 plan 共享 |
| plan_id | BI FK | |
| order_in_group | I | 执行顺序 |
| route_note | T | |
| created_by | BI | |
| created_at | DT | |

## 3. 状态机

```text
PENDING (引擎生成，待排期)
  ├─[预派/批量派]──→ SCHEDULED
  ├─[取消]─────────→ CANCELLED
  └─[合同终止]─────→ CANCELLED (批量)

SCHEDULED
  ├─[转任务]──────→ 创建 service_task, 记录 task_id；保持 SCHEDULED
  ├─[任务完成]────→ DONE
  ├─[跳过]────────→ SKIPPED（需填 skip_reason，如客户临时拒访）
  └─[取消]────────→ CANCELLED

DONE / SKIPPED / CANCELLED → 终态
```

`service_task` 状态与 `service_plan.status` 独立但联动：

- 任务关闭 → plan.status=DONE（自动）
- 任务取消 → plan 回退到 SCHEDULED，可重新排
- 任务作废 → plan 人工干预

## 4. 业务规则

### 4.1 激活合同自动铺排算法

输入：`contract` + `contract_instrument` 列表 + 合同起止。

```pseudo
for each (contract_id, instrument_id, inspection_freq, pm_freq):
    total_days = end_date - start_date
    inspection_interval = total_days / inspection_freq
    pm_interval = total_days / pm_freq

    // 巡检均匀铺排，避开开始 7 天与结束 14 天
    first_inspection_date = start_date + inspection_interval / 2
    for i in 1..inspection_freq:
        planned = first_inspection_date + (i-1) * inspection_interval
        insert service_plan(... plan_type=INSPECTION, sequence_in_year=i)

    // PM 铺到相对靠后，避开巡检日 ±3
    pm_base = start_date + total_days * 0.4
    for i in 1..pm_freq:
        planned = pm_base + (i-1) * pm_interval
        // 调整避开巡检日
        while exists inspection on planned ±3:
            planned += 3
        insert service_plan(... plan_type=PM, sequence_in_year=i)
```

**边界**：合同跨年时，计划按自然年拆分统计，但表里日期不动。

### 4.2 预派工（可选自动）

铺排时若启用"自动预派"系统参数：

- 同一客户同一周的计划尽量分给同一工程师
- 该区域签约的主修工程师优先
- 不预派则留给调度员人工排

### 4.3 合并建议（AI）

每日 08:00 批处理扫描未来 14 天计划：

- 同客户同日/近日 → 合并
- 同片区（region 前 4 位）同日 → 合并
- 合并后节约的差旅费计入建议
- 生成的建议落 `service_plan_merge` 并推送后勤

后勤接受建议 → 批量改 planned_date 统一为主日期。

### 4.4 跳过

跳过必须填原因（枚举下拉 + 自由文本）：

- `CUSTOMER_REJECT`
- `CUSTOMER_UNREACHABLE`
- `EQUIPMENT_RELOCATED`
- `HOLIDAY`
- `OTHER`

跳过计入合同履约率统计，影响季度报告。

### 4.5 超期预警

每日 07:00 批处理：

```text
for each plan where status=SCHEDULED and planned_date < today:
    create reminder (级别=HIGH) to 后勤 + 老板
    累计超 X 次标记合同为"履约风险"
```

## 5. API 契约

- `POST /api/contracts/{id}/regenerate-plans` - 手动重铺（清空未完成的计划重新生成）
- `GET /api/service-plans?contractId=&instrumentId=&from=&to=&status=&engineerId=&page=`
- `GET /api/service-plans/calendar?year=2026&month=4&engineerId=` - 日历视图
- `PUT /api/service-plans/{id}/reschedule` Body `{ plannedDate, preferredPeriod }`
- `PUT /api/service-plans/{id}/assign` Body `{ engineerId }`
- `POST /api/service-plans/{id}/skip` Body `{ reason, note }`
- `POST /api/service-plans/{id}/generate-task` - 手动转任务
- `POST /api/service-plans/batch-generate-tasks` Body `{ ids: [] }`
- `GET /api/service-plans/merge-suggestions?from=&to=` - AI 合并建议
- `POST /api/service-plans/merge` Body `{ planIds: [], mainDate, engineerId }` - 应用合并

## 6. 前端交互

### 6.1 日历视图

主文档 §10.8。

### 6.2 计划列表

- 筛选：合同、仪器、类型、状态、工程师、日期范围
- 批量操作：批量预派、批量转任务、批量调期

### 6.3 合同详情"服务计划" Tab

显示本合同全年计划的完成率与列表。

## 7. 边界与异常

1. **合同变更**：追加仪器 → 只为新增仪器铺排；移除仪器 → cancel 该仪器未完成计划
2. **工程师离职**：其预派计划自动清空 `scheduled_engineer_id`，提醒后勤
3. **计划过多**：一份合同 28 仪器 × (4+1) = 140 条计划；10 份合同 1400 条；MVP 性能不是问题，但分页必须
4. **时区**：所有 planned_date 为日历日（无时分），工程师实际到场时间由任务记录
5. **节假日**：铺排时避开周末与法定节假日（节假日表每年维护）

## 8. AI 集成点

### 8.1 合并建议 Agent

见 `14-ai-agents.md` §8.4。

### 8.2 自动预派打分

见 `07-engineer-dispatch.md`。

## 9. 测试要点

- 合同激活后计划正确生成（数量、分布、均匀）
- 跨年合同计划（起止分属不同年度）
- 合同终止批量取消
- 跳过后的超期统计
- 合并建议的 UX
- 大量计划的日历视图性能

## 10. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
