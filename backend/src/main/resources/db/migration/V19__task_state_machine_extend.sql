-- V19: Extend task state machine (EN_ROUTE, QUOTING, CANCELLED) + new tables for task domain

-- 1. Add missing columns to service_task
ALTER TABLE service_task ADD COLUMN source_ref VARCHAR(64);
ALTER TABLE service_task ADD COLUMN cancelled_at DATETIME;
ALTER TABLE service_task ADD COLUMN cancelled_reason VARCHAR(500);
ALTER TABLE service_task ADD COLUMN quotation_id BIGINT;
ALTER TABLE service_task ADD COLUMN quotation_status VARCHAR(20);
ALTER TABLE service_task ADD COLUMN quotation_approved_at DATETIME;

-- 2. task_quotation (报价)
CREATE TABLE IF NOT EXISTS task_quotation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NOT NULL,
    quote_no VARCHAR(32) NOT NULL,
    items_json TEXT,
    labor_amount DECIMAL(12,2) DEFAULT 0,
    parts_amount DECIMAL(12,2) DEFAULT 0,
    expense_amount DECIMAL(12,2) DEFAULT 0,
    tax_rate DECIMAL(5,2) DEFAULT 0,
    total_amount DECIMAL(12,2) DEFAULT 0,
    valid_days INT DEFAULT 7,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    internal_approved_by BIGINT,
    internal_approved_at DATETIME,
    customer_confirmed_by VARCHAR(64),
    customer_confirmed_at DATETIME,
    file_url VARCHAR(500),
    remark VARCHAR(500),
    created_by BIGINT,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME
);
CREATE UNIQUE INDEX uk_task_quotation_no ON task_quotation(quote_no);

-- 3. task_acceptance (验收签字)
CREATE TABLE IF NOT EXISTS task_acceptance (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NOT NULL,
    customer_signer_name VARCHAR(64),
    customer_signer_phone VARCHAR(32),
    signature_url VARCHAR(500),
    signature_mode VARCHAR(20) DEFAULT 'ONSITE',
    signed_at DATETIME,
    rating INT,
    comment VARCHAR(1000),
    report_url VARCHAR(500),
    report_generated_at DATETIME,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX uk_task_acceptance_task ON task_acceptance(task_id);

-- 4. task_worklog (现场工作日志)
CREATE TABLE IF NOT EXISTS task_worklog (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NOT NULL,
    log_type VARCHAR(20) NOT NULL,
    content VARCHAR(2000),
    file_url VARCHAR(500),
    file_size BIGINT,
    duration INT,
    lng DECIMAL(10,6),
    lat DECIMAL(10,6),
    created_by BIGINT,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_task_worklog_task ON task_worklog(task_id);

-- 5. task_diagnosis (结构化诊断记录)
CREATE TABLE IF NOT EXISTS task_diagnosis (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NOT NULL,
    symptom VARCHAR(1000),
    ai_suggestion TEXT,
    ai_used TINYINT DEFAULT 0,
    final_cause VARCHAR(500),
    solution VARCHAR(2000),
    recurrence_risk VARCHAR(500),
    diagnosed_by BIGINT,
    diagnosed_at DATETIME,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX uk_task_diagnosis_task ON task_diagnosis(task_id);
