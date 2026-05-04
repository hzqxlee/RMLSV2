-- V5: Finance + Report + Knowledge + System admin

-- ===== Finance =====
CREATE TABLE invoice (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  invoice_no      VARCHAR(50),
  customer_id     BIGINT NOT NULL,
  customer_name   VARCHAR(200),
  contract_id     BIGINT,
  task_id         BIGINT,
  invoice_type    VARCHAR(20) DEFAULT 'SPECIAL',
  amount          DECIMAL(14,2) NOT NULL,
  tax_rate        DECIMAL(5,2) DEFAULT 6.00,
  tax_amount      DECIMAL(14,2) DEFAULT 0,
  total_amount    DECIMAL(14,2) NOT NULL,
  items           TEXT,
  status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  issued_date     DATE,
  file_url        VARCHAR(500),
  remark          TEXT,
  created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_invoice_customer ON invoice(customer_id);

CREATE TABLE payment (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  customer_id     BIGINT NOT NULL,
  customer_name   VARCHAR(200),
  contract_id     BIGINT,
  invoice_id      BIGINT,
  amount          DECIMAL(14,2) NOT NULL,
  paid_date       DATE NOT NULL,
  method          VARCHAR(20) DEFAULT 'BANK_TRANSFER',
  voucher_no      VARCHAR(100),
  voucher_url     VARCHAR(500),
  remark          TEXT,
  created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_payment_customer ON payment(customer_id);

-- ===== Report =====
CREATE TABLE task_report (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id       BIGINT NOT NULL,
  report_type   VARCHAR(30) NOT NULL,
  title         VARCHAR(300),
  content_md    TEXT,
  pdf_url       VARCHAR(500),
  version       INT DEFAULT 1,
  generated_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  sent_at       TIMESTAMP NULL,
  edited_at     TIMESTAMP NULL,
  tokens        INT,
  latency_ms    INT
);
CREATE INDEX idx_tr_task ON task_report(task_id);

CREATE TABLE periodic_report (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id   BIGINT NOT NULL,
  cycle_type    VARCHAR(20) NOT NULL,
  period_start  DATE NOT NULL,
  period_end    DATE NOT NULL,
  title         VARCHAR(300),
  content_md    TEXT,
  pdf_url       VARCHAR(500),
  status        VARCHAR(20) DEFAULT 'DRAFT',
  generated_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  reviewed_at   TIMESTAMP NULL,
  sent_at       TIMESTAMP NULL
);
CREATE INDEX idx_pr_contract ON periodic_report(contract_id);

-- ===== Knowledge Base =====
CREATE TABLE knowledge_doc (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  doc_type        VARCHAR(20) NOT NULL,
  title           VARCHAR(300) NOT NULL,
  brand           VARCHAR(100),
  model           VARCHAR(100),
  category        VARCHAR(50),
  fault_tags      VARCHAR(500),
  content         TEXT,
  summary         VARCHAR(1000),
  file_url        VARCHAR(500),
  source_task_id  BIGINT,
  source_engineer_name VARCHAR(50),
  quality_score   INT DEFAULT 50,
  is_featured     TINYINT DEFAULT 0,
  usage_count     INT DEFAULT 0,
  verified_by     VARCHAR(50),
  verified_at     TIMESTAMP NULL,
  indexed         TINYINT DEFAULT 0,
  status          TINYINT DEFAULT 1,
  created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_kd_type_brand ON knowledge_doc(doc_type, brand, model);

-- ===== System Admin =====
CREATE TABLE dict_item (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  type_code  VARCHAR(50) NOT NULL,
  item_value VARCHAR(100) NOT NULL,
  label      VARCHAR(100) NOT NULL,
  sort_no    INT DEFAULT 0,
  is_default TINYINT DEFAULT 0,
  status     TINYINT DEFAULT 1
);
CREATE INDEX idx_dict_type ON dict_item(type_code);

CREATE TABLE sys_param (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  param_key   VARCHAR(100) NOT NULL UNIQUE,
  param_value TEXT,
  value_type  VARCHAR(20) DEFAULT 'STRING',
  description VARCHAR(500),
  updated_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE audit_log (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id     BIGINT,
  username    VARCHAR(50),
  action      VARCHAR(100),
  target_type VARCHAR(50),
  target_id   BIGINT,
  detail      TEXT,
  ip          VARCHAR(50),
  created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_audit_user ON audit_log(user_id, created_at);

CREATE TABLE notification (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id     BIGINT,
  category    VARCHAR(50),
  title       VARCHAR(200),
  content     TEXT,
  payload     VARCHAR(500),
  is_read     TINYINT DEFAULT 0,
  read_at     TIMESTAMP NULL,
  created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_notif_user ON notification(user_id, is_read);

-- ===== Seeds =====
INSERT INTO dict_item (type_code, item_value, label, sort_no) VALUES
  ('TASK_TYPE', 'REPAIR', '维修', 1),
  ('TASK_TYPE', 'INSPECTION', '巡检', 2),
  ('TASK_TYPE', 'PM', 'PM', 3),
  ('TASK_TYPE', 'RELOCATION', '搬迁', 4),
  ('PRIORITY', 'NORMAL', '一般', 1),
  ('PRIORITY', 'URGENT', '紧急', 2),
  ('PRIORITY', 'CRITICAL', '重大', 3),
  ('INDUSTRY', 'INSPECTION', '质检', 1),
  ('INDUSTRY', 'CDC', '疾控', 2),
  ('INDUSTRY', 'METROLOGY', '计量', 3),
  ('INDUSTRY', 'AGRI', '农科', 4),
  ('INDUSTRY', 'HOSPITAL', '医院', 5),
  ('INDUSTRY', 'UNIVERSITY', '高校', 6);

INSERT INTO sys_param (param_key, param_value, value_type, description) VALUES
  ('STAFF_DIRECT_APPROVE_LIMIT', '500', 'NUMBER', '后勤小额直批上限（元）'),
  ('EXPENSE_AUTO_APPROVE_LIMIT', '50', 'NUMBER', '差旅小额自动批上限（元）'),
  ('APPROVED_PURCHASE_EXPIRE_DAYS', '30', 'NUMBER', '已批采购申请过期天数'),
  ('CONTRACT_RENEWAL_REMIND_DAYS', '60', 'NUMBER', '合同到期提醒天数'),
  ('AI_MODEL_VERSION', 'hunyuan-2.0-instruct', 'STRING', '当前启用的 AI 模型');

INSERT INTO audit_log (user_id, username, action, target_type, target_id, detail, ip) VALUES
  (1, 'boss', 'contract.approve', 'Contract', 1, '批准合同 HT202604-0012', '127.0.0.1'),
  (2, 'staff1', 'customer.create', 'Customer', 5, '新建客户 深圳市第一医院', '127.0.0.1'),
  (3, 'eng1', 'task.transition', 'ServiceTask', 5, '任务 T-2604-005 推进到 ONSITE', '127.0.0.1'),
  (1, 'boss', 'purchase.approve', 'PurchaseRequest', 3, '批准采购万用表', '127.0.0.1');

INSERT INTO invoice (invoice_no, customer_id, customer_name, contract_id, invoice_type, amount, tax_rate, tax_amount, total_amount, items, status, issued_date) VALUES
  ('04418800001234567', 1, '广东省XX质检院', 1, 'SPECIAL', 226415.09, 6.00, 13584.91, 240000.00, '[{"name":"包年维保服务费（上半年）","qty":1,"unitPrice":226415.09}]', 'ISSUED', TIMESTAMPADD(DAY, -30, CURRENT_DATE())),
  ('04418800001234568', 2, '广州疾控中心', 2, 'SPECIAL', 51886.79, 6.00, 3113.21, 55000.00, '[{"name":"包年维保首款","qty":1,"unitPrice":51886.79}]', 'ISSUED', TIMESTAMPADD(DAY, -20, CURRENT_DATE())),
  (NULL, 3, '东莞市计量所', 3, 'SPECIAL', 130000.00, 6.00, 7800.00, 137800.00, '[{"name":"包年维保首款"}]', 'DRAFT', NULL);

INSERT INTO payment (customer_id, customer_name, contract_id, invoice_id, amount, paid_date, method, voucher_no) VALUES
  (1, '广东省XX质检院', 1, 1, 120000.00, TIMESTAMPADD(DAY, -5, CURRENT_DATE()), 'BANK_TRANSFER', 'BJ20260412001'),
  (2, '广州疾控中心',   2, 2, 55000.00, TIMESTAMPADD(DAY, -10, CURRENT_DATE()), 'BANK_TRANSFER', 'BJ20260407001');

INSERT INTO knowledge_doc (doc_type, title, brand, model, category, fault_tags, summary, quality_score, is_featured, usage_count) VALUES
  ('MANUAL', 'Agilent HP6890 维护手册',       'Agilent', 'HP6890', '色谱-气相', '点火故障,检测器,泵', 'HP6890 气相色谱仪完整维护手册，含拆装/校准/常见故障', 80, 1, 24),
  ('CASE',   'HP6890 Err 23 点火失败',        'Agilent', 'HP6890', '色谱-气相', 'Err 23,点火故障,线圈', '点火线圈老化导致 Err 23，更换原厂线圈即可修复，工时 1.5h', 85, 1, 8),
  ('EXPERT', 'Agilent 液相 1260 泵压不稳排查', 'Agilent', '1260',   '色谱-液相', '泵压,密封圈',        '按顺序：检查流动相脱气 → 密封圈老化 → 柱塞磨损', 90, 1, 12),
  ('CASE',   'Shimadzu GC-2010 基线漂移',     'Shimadzu', 'GC-2010','色谱-气相', '基线漂移,载气',      '多见于载气纯度不足或隔垫漏气，先换隔垫后检查载气', 75, 0, 4),
  ('SOP',    '仪器现场巡检标准流程 SOP',      NULL,       NULL,     NULL,        'SOP,巡检',          '巡检 12 项标准动作，覆盖外观/电气/软件/性能', 80, 1, 32);

INSERT INTO notification (user_id, category, title, content) VALUES
  (1, 'APPROVAL', '有 2 份采购申请待审批', 'PR-2604-011 / PR-2604-012'),
  (2, 'SLA_ALERT', 'T-2604-001 即将超时', 'SLA 剩余 < 1 小时'),
  (3, 'TASK_ASSIGNED', '新任务已派给你', 'T-2604-003 季度巡检');
