-- V3: Service Task + Engineer + Service Plan

CREATE TABLE engineer (
  id                 BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id            BIGINT,
  real_name          VARCHAR(50) NOT NULL,
  phone              VARCHAR(20),
  employee_no        VARCHAR(30),
  is_outsourced      TINYINT NOT NULL DEFAULT 0,
  outsource_company  VARCHAR(200),
  region             VARCHAR(50) DEFAULT 'DONGGUAN',
  skills             TEXT,
  level              VARCHAR(20),
  status             VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
  hourly_rate        DECIMAL(10,2) DEFAULT 80.00,
  avatar_color       VARCHAR(10),
  created_at         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE service_task (
  id                   BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_no              VARCHAR(30) NOT NULL UNIQUE,
  task_type            VARCHAR(20) NOT NULL,
  source               VARCHAR(20) NOT NULL DEFAULT 'STAFF',
  contract_id          BIGINT,
  customer_id          BIGINT NOT NULL,
  site_id              BIGINT,
  instrument_id        BIGINT,
  fault_desc           TEXT,
  priority             VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
  sla_arrive_deadline  TIMESTAMP NULL,
  sla_fix_deadline     TIMESTAMP NULL,
  expected_arrive_at   TIMESTAMP NULL,
  status               VARCHAR(20) NOT NULL DEFAULT 'NEW',
  primary_engineer_id  BIGINT,
  is_free              TINYINT NOT NULL DEFAULT 0,
  arrived_at           TIMESTAMP NULL,
  finished_at          TIMESTAMP NULL,
  closed_at            TIMESTAMP NULL,
  total_cost           DECIMAL(14,2) DEFAULT 0,
  rating               INT,
  ai_intake_raw        TEXT,
  ai_diagnosis_raw     TEXT,
  remark               TEXT,
  created_by           BIGINT,
  created_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_task_status ON service_task(status);
CREATE INDEX idx_task_contract ON service_task(contract_id);
CREATE INDEX idx_task_customer ON service_task(customer_id);
CREATE INDEX idx_task_engineer ON service_task(primary_engineer_id);

CREATE TABLE task_engineer (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id     BIGINT NOT NULL,
  engineer_id BIGINT NOT NULL,
  role        VARCHAR(20) NOT NULL DEFAULT 'LEAD',
  joined_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_task_eng UNIQUE (task_id, engineer_id)
);

CREATE TABLE service_plan (
  id                     BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id            BIGINT NOT NULL,
  instrument_id          BIGINT NOT NULL,
  plan_type              VARCHAR(20) NOT NULL,
  sequence_in_year       INT,
  planned_date           DATE NOT NULL,
  status                 VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  task_id                BIGINT,
  scheduled_engineer_id  BIGINT,
  created_at             TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_plan_date ON service_plan(planned_date, status);
CREATE INDEX idx_plan_contract ON service_plan(contract_id);

-- Seed engineers
INSERT INTO engineer (real_name, phone, employee_no, is_outsourced, skills, level, status, hourly_rate, avatar_color) VALUES
  ('张工', '13800000003', 'E001', 0, 'Agilent-气相,Agilent-液相,Mettler-天平', 'SENIOR', 'AVAILABLE', 80.00, '#1890ff'),
  ('李工', '13800000004', 'E002', 0, 'Agilent-液相,Waters-质谱,通用', 'SENIOR', 'AVAILABLE', 80.00, '#67c23a'),
  ('王工', '13800000005', 'E003', 1, 'Thermo-ICP,PerkinElmer-光谱', 'EXPERT', 'AVAILABLE', 150.00, '#e6a23c');

-- Seed tasks spanning different states to populate the kanban
INSERT INTO service_task (task_no, task_type, source, contract_id, customer_id, site_id, instrument_id, fault_desc, priority, status, primary_engineer_id, is_free, sla_arrive_deadline, expected_arrive_at, remark) VALUES
  ('T-2604-001', 'REPAIR',    'QR',       1, 1, 1, 1, 'HP6890 开机报 Err 23，点火不成功', 'URGENT',   'NEW',        NULL, 1, TIMESTAMPADD(HOUR, 3, CURRENT_TIMESTAMP()),  TIMESTAMPADD(HOUR, 2, CURRENT_TIMESTAMP()), '客户扫码自助报修'),
  ('T-2604-002', 'REPAIR',    'CUSTOMER', 1, 1, 2, 2, '液相 1260 泵压波动异常',          'NORMAL',   'NEW',        NULL, 1, TIMESTAMPADD(HOUR, 20, CURRENT_TIMESTAMP()), TIMESTAMPADD(HOUR, 8, CURRENT_TIMESTAMP()),  '电话报修'),
  ('T-2604-003', 'INSPECTION','PLAN',     1, 1, 1, 1, '季度巡检',                         'NORMAL',   'DISPATCHED', 1,    1, NULL, TIMESTAMPADD(DAY, 1, CURRENT_TIMESTAMP()), '计划自动生成'),
  ('T-2604-004', 'PM',        'PLAN',     2, 2, 4, 5, '年度预防性维护 - 1260 液相',       'NORMAL',   'DISPATCHED', 2,    1, NULL, TIMESTAMPADD(DAY, 2, CURRENT_TIMESTAMP()), '年度 PM'),
  ('T-2604-005', 'REPAIR',    'STAFF',    NULL, 3, 5, NULL, 'ICP-OES 等离子体不稳',       'URGENT',   'ONSITE',     1,    0, TIMESTAMPADD(HOUR, -2, CURRENT_TIMESTAMP()), TIMESTAMPADD(HOUR, -1, CURRENT_TIMESTAMP()), '非合同客户'),
  ('T-2604-006', 'REPAIR',    'QR',       1, 1, 3, 3, '电子天平示值漂移',                  'NORMAL',   'DIAGNOSED',  1,    1, NULL, NULL, '已诊断完毕，准备处理'),
  ('T-2604-007', 'PM',        'PLAN',     4, 4, 6, 7, 'HP6890 年度 PM',                    'NORMAL',   'DONE',       2,    1, NULL, NULL, '已完工待验收'),
  ('T-2604-008', 'REPAIR',    'CUSTOMER', 1, 1, 1, 1, '更换点火线圈完工',                   'URGENT',   'VERIFIED',   1,    1, NULL, NULL, '客户已签字'),
  ('T-2604-009', 'INSPECTION','PLAN',     2, 2, 4, 6, '季度巡检 - 天平',                    'NORMAL',   'CLOSED',     2,    1, NULL, NULL, '已归档');

-- Set arrived_at/finished_at/closed_at for realism
UPDATE service_task SET arrived_at=TIMESTAMPADD(HOUR, -3, CURRENT_TIMESTAMP()) WHERE status IN ('ONSITE', 'DIAGNOSED', 'DONE', 'VERIFIED', 'CLOSED');
UPDATE service_task SET finished_at=TIMESTAMPADD(HOUR, -1, CURRENT_TIMESTAMP()) WHERE status IN ('DONE', 'VERIFIED', 'CLOSED');
UPDATE service_task SET closed_at=TIMESTAMPADD(DAY, -1, CURRENT_TIMESTAMP()) WHERE status = 'CLOSED';

-- task_engineer links
INSERT INTO task_engineer (task_id, engineer_id, role) VALUES
  (3, 1, 'LEAD'), (4, 2, 'LEAD'), (5, 1, 'LEAD'), (6, 1, 'LEAD'),
  (7, 2, 'LEAD'), (8, 1, 'LEAD'), (9, 2, 'LEAD');

-- Service plans: for contract 1, generate 4 inspections + 1 PM per instrument spread in year
-- Simple seeds for calendar demo
INSERT INTO service_plan (contract_id, instrument_id, plan_type, sequence_in_year, planned_date, status, scheduled_engineer_id) VALUES
  (1, 1, 'INSPECTION', 2, TIMESTAMPADD(DAY, 1, CURRENT_DATE()), 'PENDING', 1),
  (1, 2, 'INSPECTION', 2, TIMESTAMPADD(DAY, 2, CURRENT_DATE()), 'PENDING', 1),
  (1, 3, 'INSPECTION', 1, TIMESTAMPADD(DAY, 3, CURRENT_DATE()), 'PENDING', 2),
  (1, 1, 'PM',         1, TIMESTAMPADD(DAY, 7, CURRENT_DATE()), 'PENDING', 1),
  (1, 2, 'PM',         1, TIMESTAMPADD(DAY, 10, CURRENT_DATE()), 'PENDING', 2),
  (2, 5, 'INSPECTION', 2, TIMESTAMPADD(DAY, 4, CURRENT_DATE()), 'PENDING', 2),
  (2, 6, 'INSPECTION', 1, TIMESTAMPADD(DAY, 5, CURRENT_DATE()), 'PENDING', 2),
  (4, 7, 'INSPECTION', 2, TIMESTAMPADD(DAY, 6, CURRENT_DATE()), 'PENDING', 2),
  (4, 7, 'PM',         1, TIMESTAMPADD(DAY, 14, CURRENT_DATE()), 'PENDING', 1),
  (1, 1, 'INSPECTION', 3, TIMESTAMPADD(DAY, 22, CURRENT_DATE()), 'PENDING', 1),
  (1, 2, 'INSPECTION', 3, TIMESTAMPADD(DAY, 25, CURRENT_DATE()), 'PENDING', 1);
