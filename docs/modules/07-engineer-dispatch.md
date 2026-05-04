# 07 · 工程师与派工

## 1. 概述

**目标**：工程师主档、工时单价、地理标签、技能标签、排班，以及智能派工。

**未来扩展**：全国布点后，区域维度上升为一级数据；当前东莞统一派出。

## 2. 数据模型

### 2.1 `engineer` 工程师档案

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| user_id | BI FK UK | 是 | 关联 sys_user |
| employee_no | S(30) | 否 | 工号（自有工程师） |
| is_outsourced | TI | 是 | 0=自有 1=外协 |
| outsource_company | S(200) | 否 | 外协所属公司 |
| outsource_contract_url | S(500) | 否 | 合作协议/保密协议 |
| region | S(50) | 是 | 默认 `DONGGUAN`；未来可 `GZ`/`SZ` 等 |
| home_address | S(300) | 否 | 默认出发地（影响差旅算法） |
| home_lng, home_lat | DEC(10,6) | 否 | |
| skills | JSON | 是 | 技能标签数组 `["Agilent-气相", "Shimadzu-液相", "Mettler-天平"]` |
| certifications | JSON | 否 | `[{name, number, expiry}]` |
| entry_date | D | 否 | 入职/合作开始 |
| level | S(20) | 否 | `JUNIOR`/`SENIOR`/`EXPERT` |
| status | S(20) | 是 | `AVAILABLE`/`BUSY`/`OFFDUTY`/`ARCHIVED` |
| current_lng, current_lat | DEC(10,6) | 否 | 实时位置（工程师 App 上报）|
| last_location_time | DT | 否 | |
| created_at | DT | 是 | |

### 2.2 `engineer_rate` 工时单价

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| engineer_id | BI FK | |
| hourly_rate | DEC(10,2) | 内部核算单价 |
| effective_from | D | 生效日 |
| effective_to | D | 失效日（可空=持续） |
| created_at | DT | |

**规则**：按 event_time 取对应区间单价；单价变更追加新行，不修改历史行。

### 2.3 `engineer_schedule` 排班

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| engineer_id | BI FK | |
| date | D | |
| time_slot | S(20) | `AM`/`PM`/`FULL`/`OFF` |
| task_id | BI | 占用任务 |
| plan_id | BI | 占用计划 |
| note | S(200) | |

### 2.4 `engineer_skill_match` 技能-型号匹配（可选优化）

便于查询"能修 HP6890 的工程师"：

| engineer_id | model_master_id | competence (0-100) |
| --- | --- | --- |

通过案例历史自动推算 + 人工标注。

### 2.5 `engineer_leave` 请假/休假

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| engineer_id | BI FK | |
| leave_type | S(20) | `ANNUAL`/`SICK`/`PERSONAL`/`TRAINING` |
| start_date, end_date | D | |
| approved_by | BI | BOSS |
| approved_at | DT | |
| status | S(20) | `PENDING`/`APPROVED`/`REJECTED` |

## 3. 业务规则

### 3.1 技能标签建议

新建工程师时引导填 3-5 个技能标签；后续系统根据完成任务自动推荐增补。

### 3.2 实时位置

- App 前台运行时每 5 分钟上报 lng/lat
- 后台运行每 30 分钟上报（尊重电池）
- 仅当工程师有"进行中任务"时才持续上报
- 上报接口 `/api/engineers/me/location`

### 3.3 状态自动切换

- 任何任务状态变 EN_ROUTE → engineer.status=BUSY
- 所有任务都 DONE/CLOSED 后 30 分钟 → status=AVAILABLE
- 请假期内 → OFFDUTY

### 3.4 调度打分算法

```pseudo
score = 0.30 * sla_urgency_score
      + 0.25 * (1 - normalized_distance)
      + 0.25 * (1 - workload_score)
      + 0.20 * skill_match_score
      - 0.05 * recent_fail_rate_penalty

sla_urgency_score = SLA 剩余时间越少分越高
normalized_distance = 工程师当前位置到任务 site 的距离归一化
workload_score = 未来 3 天已排工时 / 24h
skill_match_score = 依据 engineer_skill_match 与任务仪器型号
recent_fail_rate_penalty = 该工程师近 30 天客户评分 <3 的比例
```

输出：每位候选工程师的 0-100 分和理由文案。

### 3.5 外协工程师特殊规则

- 技能标签可能更窄（专修某品牌）
- 单价更高（hourly_rate 反映）
- 数据可见度受限：合同原文不可读、报价金额字段隐藏
- 有专项结算：按月/按任务（见 §3.6）

### 3.6 外协结算

月末触发：

```pseudo
for each outsourced engineer:
    actual_hours = sum(task_timesheet in this month)
    settlement_amount = actual_hours * rate
    generate settlement note → BOSS 审批 → 财务付款
```

落表 `outsource_settlement`（本文档暂不定义表结构，二期实现）。

## 4. API 契约

### 4.1 工程师

- `GET /api/engineers?keyword=&isOutsourced=&region=&status=&skillTag=&page=`
- `GET /api/engineers/{id}`
- `POST /api/engineers` - 同时创建 sys_user 或关联已有
- `PUT /api/engineers/{id}`
- `POST /api/engineers/{id}/archive`
- `GET /api/engineers/{id}/workload?from=&to=` - 工时统计
- `GET /api/engineers/{id}/schedule?month=2026-04`
- `POST /api/engineers/{id}/rate` - 新增/更新单价（写新行）

### 4.2 排班

- `GET /api/schedule?date=&engineerIds=`
- `POST /api/schedule` Body `{ engineerId, date, timeSlot, note }`
- `POST /api/leave` 请假申请

### 4.3 实时位置

- `POST /api/engineers/me/location` Body `{ lng, lat }`
- `GET /api/engineers/locations?ids=[]` - 地图显示

### 4.4 智能派工

- `POST /api/dispatch/recommend` Body `{ taskId }` → 返回候选列表 Top3
- `POST /api/dispatch/auto-assign` Body `{ taskIds: [] }` 批量自动派

## 5. 前端交互

### 5.1 工程师管理

- 列表：姓名/工号、外协标、区域、技能、当前状态、当前位置
- 详情：档案 + 工时/任务历史 + 排班日历 + 单价变更日志

### 5.2 派工中心

- 左：待派任务列表
- 右：地图 + 候选工程师标记
- 支持拖动任务卡到工程师进行派工

### 5.3 日历工程师维度视图

见主文档 §10.8，可切换"工程师行 × 日期列"。

## 6. 边界与异常

1. **自有/外协切换**：一般不切换；如发生，仅允许由 BOSS 操作并写审计
2. **请假期内被派**：系统拦截，提示 `OFF_DUTY`
3. **跨区域派工**：当前仅东莞，未开启多区域限制；未来加规则
4. **已归档工程师**：不出现在派工候选
5. **单价生效**：新单价保存时效期不得与已有 effective_* 重叠

## 7. AI 集成点

### 7.1 调度 Agent

见 `14-ai-agents.md` §8.4。

### 7.2 技能自学习

每当任务 CLOSED 且 engineer 表现评分 >4：

- 把该任务的 instrument_model 作为 engineer 新增/强化的技能
- 写 `engineer_skill_match`，competence += 5

## 8. 测试要点

- 单价时间区间查询准确
- 调度评分合理性（几种极端场景）
- 多工程师协作下工时归集
- 外协字段隔离

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
