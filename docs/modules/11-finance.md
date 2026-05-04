# 11 · 财务

## 1. 概述

**目标**：开票、回款登记、应收账款、毛利汇总。政府客户回款周期长，应收管理是核心。

**范围**：MVP 不做完整会计分录，仅做业务层面的开票与回款。后期可与金蝶/用友对接。

## 2. 数据模型

### 2.1 `invoice` 发票

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| invoice_no | S(50) | 否 | 税务发票号（开具后填） |
| invoice_title | S(200) | 是 | 开票抬头（从 customer 继承） |
| invoice_tax_no | S(50) | 否 | |
| customer_id | BI FK | 是 | |
| contract_id | BI FK | 否 | 关联合同 |
| task_id | BI FK | 否 | 或关联具体任务（维修/搬迁一次性） |
| invoice_type | S(20) | 是 | `SPECIAL`（增值税专票）/`NORMAL`（普票） |
| amount | DEC(14,2) | 是 | 不含税价 |
| tax_rate | DEC(5,2) | 是 | 6/13/6.5 等 |
| tax_amount | DEC(14,2) | 是 | |
| total_amount | DEC(14,2) | 是 | 含税总额 |
| items | JSON | 否 | 开票明细 `[{name, qty, unit, price, tax}]` |
| status | S(20) | 是 | `DRAFT`/`SUBMITTED`（提交税局）/`ISSUED`（已开）/`VOID`（作废） |
| issued_date | D | 否 | |
| file_url | S(500) | 否 | 税务发票扫描件 |
| requested_by | BI | 是 | 申请人 |
| issued_by | BI | 否 | 开票人 |
| remark | T | 否 | |
| created_at | DT | 是 | |

### 2.2 `payment` 回款登记

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| customer_id | BI FK | 是 | |
| contract_id | BI FK | 否 | |
| paid_amount | DEC(14,2) | 是 | |
| paid_date | D | 是 | |
| method | S(20) | 是 | `BANK_TRANSFER`/`CHEQUE`/`CASH`/`OTHER` |
| bank_name | S(200) | 否 | |
| voucher_no | S(100) | 否 | 银行流水号 |
| voucher_url | S(500) | 否 | 回款凭证图片 |
| allocated_to | JSON | 否 | 冲抵关系 `[{invoiceId, amount}]` |
| remark | T | 否 | |
| recorded_by | BI | 是 | |
| created_at | DT | 是 | |

### 2.3 `invoice_payment` 发票-回款关系（多对多）

一笔回款可以冲抵多张发票；一张发票可以分多次回款。

| id | invoice_id | payment_id | allocated_amount | allocated_at |

### 2.4 `receivable_snapshot` 应收账款快照（定时刷新）

便于账龄分析。

| customer_id | total_invoiced | total_paid | outstanding | overdue_0_30 | overdue_31_60 | overdue_61_90 | overdue_90plus | snapshot_at |

每日 02:00 刷新。

## 3. 业务规则

### 3.1 开票申请

触发：

- 维修/搬迁任务 VERIFIED 后 → 自动生成开票草稿（items 自动汇总报价内容）
- 合同阶段性付款节点 → 系统自动提醒生成开票草稿
- 手动创建

申请流程：

1. STAFF 创建开票草稿 → 填 items、税率
2. 提交 → BOSS 审批（金额超阈值时；小额可免）
3. 税务系统开具 → 填 invoice_no、issued_date、file_url → status=ISSUED
4. 送客户

### 3.2 回款登记

1. 银行回单/转账到账 → STAFF 登记
2. 填金额、方式、凭证
3. 选择冲抵的发票（允许部分冲抵）
4. 系统自动更新应收

### 3.3 应收账款计算

```sql
SELECT
  c.id,
  SUM(i.total_amount) as total_invoiced,
  COALESCE((
    SELECT SUM(ip.allocated_amount)
    FROM invoice_payment ip
    JOIN invoice i2 ON i2.id = ip.invoice_id
    WHERE i2.customer_id = c.id
  ), 0) as total_paid,
  ... - ... as outstanding
FROM customer c
LEFT JOIN invoice i ON i.customer_id = c.id AND i.status='ISSUED'
GROUP BY c.id;
```

### 3.4 账龄分析

基于 invoice.issued_date：

- 0-30 天：outstanding 在此时间段的发票部分
- 31-60
- 61-90
- 90+

### 3.5 回款预测（AI）

基于历史：

- 该客户历次发票的平均回款周期
- 同行业平均周期
- 合同付款条款

输出每张未结发票的预期回款日期 + 置信度。

### 3.6 发票作废

- 状态 ISSUED 的发票只能 VOID，不能改其他字段
- VOID 需 BOSS 审批，系统自动撤销 invoice_payment 关系并回退 payment

## 4. API 契约

### 4.1 发票

- `GET /api/invoices?customerId=&contractId=&status=&from=&to=&page=`
- `GET /api/invoices/{id}`
- `POST /api/invoices` 创建草稿
- `PUT /api/invoices/{id}` 修改（仅 DRAFT）
- `POST /api/invoices/{id}/submit` 提交
- `POST /api/invoices/{id}/issue` Body `{ invoiceNo, issuedDate, fileUrl }`
- `POST /api/invoices/{id}/void` Body `{ reason }` (BOSS)
- `POST /api/invoices/{id}/send-to-customer` 推送小程序/邮箱

### 4.2 回款

- `GET /api/payments?customerId=&from=&to=&page=`
- `POST /api/payments` 登记回款
- `PUT /api/payments/{id}` 修改冲抵
- `DELETE /api/payments/{id}` 作废（有冲抵关系时需反向撤销）

### 4.3 应收

- `GET /api/receivables?customerId=` 总览
- `GET /api/receivables/aging` 账龄表
- `GET /api/receivables/overdue?days=30` 逾期列表
- `GET /api/receivables/forecast?customerId=` AI 预测

## 5. 前端交互

### 5.1 开票管理

- 列表：发票号、客户、合同、金额、状态、开票日期
- 详情：items 明细、PDF 预览

### 5.2 回款管理

- 登记页：选择客户 → 自动列出未结发票 → 勾选冲抵 + 金额
- 支持一键上传凭证

### 5.3 应收账款看板

- 账龄表（0-30/31-60/61-90/90+）
- 逾期 TOP 客户
- 回款预测趋势

## 6. 边界与异常

1. **发票号唯一**：同客户同年不能重复
2. **超额冲抵**：回款冲抵金额 > 发票金额拦截
3. **跨年度统计**：财务年度按自然年，不切换
4. **人民币单位**：一律到元（DEC(14,2)）；小程序展示万元需前端换算

## 7. AI 集成点

### 7.1 回款预测

见 §3.5。

### 7.2 催收话术

输入：发票 + 客户历史回款习惯
输出：三个版本的催款话术（温和/提醒/紧急）供 STAFF 选择发送

### 7.3 开票 items 自动生成

任务 VERIFIED 后 → AI 根据任务类型 + 合同类型 + 报价内容 → 起草 items。

## 8. 测试要点

- 部分冲抵与完全冲抵
- 发票作废回退回款关系
- 账龄分组日期边界
- 跨合同同客户回款
- 金额精度（乘除不丢精度）

## 9. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
