-- V4: Inventory + Procurement + Cost management

-- ===== Inventory =====
CREATE TABLE parts (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  sku           VARCHAR(50) NOT NULL UNIQUE,
  name          VARCHAR(200) NOT NULL,
  brand         VARCHAR(100),
  category      VARCHAR(50),
  spec          VARCHAR(200),
  unit          VARCHAR(20) DEFAULT '个',
  safety_stock  INT DEFAULT 0,
  avg_price     DECIMAL(10,2) DEFAULT 0,
  remark        TEXT,
  status        TINYINT DEFAULT 1,
  created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE inventory (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  item_type  VARCHAR(20) NOT NULL DEFAULT 'PARTS',
  item_id    BIGINT NOT NULL,
  warehouse  VARCHAR(50) DEFAULT 'MAIN',
  qty        DECIMAL(10,2) NOT NULL DEFAULT 0,
  avg_cost   DECIMAL(10,2) DEFAULT 0,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_inv_item ON inventory(item_type, item_id);

CREATE TABLE inventory_flow (
  id                    BIGINT PRIMARY KEY AUTO_INCREMENT,
  item_type             VARCHAR(20) NOT NULL DEFAULT 'PARTS',
  item_id               BIGINT NOT NULL,
  flow_type             VARCHAR(20) NOT NULL,
  qty                   DECIMAL(10,2) NOT NULL,
  unit_price            DECIMAL(10,2),
  total_amount          DECIMAL(14,2),
  warehouse             VARCHAR(50) DEFAULT 'MAIN',
  ref_type              VARCHAR(20),
  purchase_request_id   BIGINT,
  task_id               BIGINT,
  cost_owner            VARCHAR(20),
  operator_id           BIGINT,
  operator_name         VARCHAR(50),
  remark                VARCHAR(300),
  created_at            TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_flow_item ON inventory_flow(item_type, item_id, created_at);
CREATE INDEX idx_flow_task ON inventory_flow(task_id);

-- ===== Procurement =====
CREATE TABLE purchase_request (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  request_no       VARCHAR(30) NOT NULL UNIQUE,
  applicant_id     BIGINT NOT NULL,
  applicant_name   VARCHAR(50),
  task_id          BIGINT,
  req_type         VARCHAR(20) DEFAULT 'PARTS',
  priority         VARCHAR(20) DEFAULT 'NORMAL',
  reason           TEXT,
  total_estimated  DECIMAL(14,2) DEFAULT 0,
  total_actual     DECIMAL(14,2),
  status           VARCHAR(30) NOT NULL DEFAULT 'PENDING_REVIEW',
  review_comment   TEXT,
  approve_comment  TEXT,
  reject_reason    TEXT,
  reviewed_by      BIGINT,
  reviewed_at      TIMESTAMP NULL,
  approved_by      BIGINT,
  approved_at      TIMESTAMP NULL,
  purchased_by     BIGINT,
  purchased_at     TIMESTAMP NULL,
  arrived_at       TIMESTAMP NULL,
  stocked_at       TIMESTAMP NULL,
  remark           TEXT,
  created_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_pr_status ON purchase_request(status);

CREATE TABLE purchase_request_item (
  id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
  request_id          BIGINT NOT NULL,
  sort_no             INT,
  name                VARCHAR(200) NOT NULL,
  spec                VARCHAR(200),
  qty                 DECIMAL(10,2) NOT NULL,
  unit                VARCHAR(20) DEFAULT '个',
  est_unit_price      DECIMAL(10,2),
  actual_unit_price   DECIMAL(10,2),
  source_platform     VARCHAR(20),
  source_url          VARCHAR(800),
  source_title        VARCHAR(500),
  source_price        DECIMAL(10,2),
  seller_name         VARCHAR(200),
  seller_rating       VARCHAR(20),
  photo_urls          TEXT,
  remark              VARCHAR(300),
  parts_id            BIGINT,
  received_qty        DECIMAL(10,2) DEFAULT 0
);
CREATE INDEX idx_pri_request ON purchase_request_item(request_id);

CREATE TABLE purchase_request_approval (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  request_id  BIGINT NOT NULL,
  actor_id    BIGINT,
  actor_name  VARCHAR(50),
  actor_role  VARCHAR(20),
  action      VARCHAR(20),
  comment     TEXT,
  acted_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_pra_request ON purchase_request_approval(request_id);

-- ===== Cost Management =====
CREATE TABLE task_timesheet (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id       BIGINT NOT NULL,
  engineer_id   BIGINT NOT NULL,
  event_type    VARCHAR(20) NOT NULL,
  event_time    TIMESTAMP NOT NULL,
  lng           DECIMAL(10,6),
  lat           DECIMAL(10,6),
  source        VARCHAR(20) DEFAULT 'APP',
  note          VARCHAR(200),
  created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_ts_task_eng ON task_timesheet(task_id, engineer_id, event_time);

CREATE TABLE task_expense (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id          BIGINT NOT NULL,
  engineer_id      BIGINT,
  engineer_name    VARCHAR(50),
  expense_type     VARCHAR(20),
  amount           DECIMAL(10,2),
  occurred_on      DATE,
  invoice_url      VARCHAR(500),
  approval_status  VARCHAR(20) DEFAULT 'PENDING',
  approver_id      BIGINT,
  approved_at      TIMESTAMP NULL,
  reject_reason    VARCHAR(200),
  remark           VARCHAR(300),
  created_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_te_task ON task_expense(task_id);

CREATE TABLE task_parts_usage (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id     BIGINT NOT NULL,
  parts_id    BIGINT,
  parts_name  VARCHAR(200),
  qty         DECIMAL(10,2),
  unit_cost   DECIMAL(10,2),
  total_cost  DECIMAL(14,2),
  cost_owner  VARCHAR(20) DEFAULT 'CONTRACT',
  remark      VARCHAR(200),
  used_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_tpu_task ON task_parts_usage(task_id);

CREATE TABLE task_cost_summary (
  task_id               BIGINT PRIMARY KEY,
  labor_cost            DECIMAL(14,2) DEFAULT 0,
  parts_cost_bear       DECIMAL(14,2) DEFAULT 0,
  parts_cost_billable   DECIMAL(14,2) DEFAULT 0,
  expense_cost          DECIMAL(14,2) DEFAULT 0,
  total_cost            DECIMAL(14,2) DEFAULT 0,
  revenue               DECIMAL(14,2) DEFAULT 0,
  gross_profit          DECIMAL(14,2) DEFAULT 0,
  total_hours           DECIMAL(10,2) DEFAULT 0,
  engineer_count        INT DEFAULT 0,
  updated_at            TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Seed some parts and stock
INSERT INTO parts (sku, name, brand, category, unit, safety_stock, avg_price) VALUES
  ('P-IGN-6890',   '点火线圈 G1530-xx',        'Agilent',     '色谱-气相', '个', 5, 265.00),
  ('P-SEA-1260',   '液相泵密封件套装',          'Agilent',     '色谱-液相', '套', 4, 310.00),
  ('P-FIL-UNIV',   '0.22μm 过滤膜',             '通用',         '前处理',   '张', 30, 1.20),
  ('P-LMP-UV',     '紫外光源灯',                'PerkinElmer', '光谱',     '个', 2, 1800.00),
  ('P-COL-HP5MS',  'HP-5MS 色谱柱 30m',         'Agilent',     '色谱-气相', '根', 4, 1750.00),
  ('P-VAL-INJ',    '进样阀密封件',              'Waters',      '色谱-液相', '个', 4, 220.00);

INSERT INTO inventory (item_type, item_id, warehouse, qty, avg_cost) VALUES
  ('PARTS', 1, 'MAIN', 3, 265.00),
  ('PARTS', 2, 'MAIN', 2, 310.00),
  ('PARTS', 3, 'MAIN', 88, 1.20),
  ('PARTS', 4, 'MAIN', 1, 1800.00),
  ('PARTS', 5, 'MAIN', 4, 1750.00),
  ('PARTS', 6, 'MAIN', 6, 220.00);

INSERT INTO inventory_flow (item_type, item_id, flow_type, qty, unit_price, total_amount, ref_type, operator_name) VALUES
  ('PARTS', 1, 'IN', 3, 265.00, 795.00, 'PURCHASE', '李后勤'),
  ('PARTS', 2, 'IN', 2, 310.00, 620.00, 'PURCHASE', '李后勤'),
  ('PARTS', 3, 'IN', 100, 1.20, 120.00, 'PURCHASE', '李后勤'),
  ('PARTS', 4, 'IN', 1, 1800.00, 1800.00, 'PURCHASE', '李后勤'),
  ('PARTS', 3, 'OUT', 12, 1.20, 14.40, 'TASK', '张工'),
  ('PARTS', 5, 'IN', 4, 1750.00, 7000.00, 'PURCHASE', '李后勤');

-- Seed purchase requests
INSERT INTO purchase_request (request_no, applicant_id, applicant_name, task_id, priority, reason, total_estimated, status) VALUES
  ('PR-2604-012', 3, '张工',  1, 'URGENT', 'HP6890 点火线圈老化，紧急更换', 580.00, 'PENDING_APPROVAL'),
  ('PR-2604-011', 3, '张工',  2, 'NORMAL', '液相 1260 泵密封件备件补充',     1280.00, 'PENDING_APPROVAL'),
  ('PR-2604-010', 3, '张工',  NULL, 'NORMAL', '福禄克数字万用表（工具补充）', 380.00, 'APPROVED'),
  ('PR-2604-009', 1, '老板',  NULL, 'NORMAL', '办公耗材整批补充',            120.00, 'STOCKED');

INSERT INTO purchase_request_item (request_id, sort_no, name, qty, unit, est_unit_price, source_platform, source_url, source_title, source_price, seller_name, seller_rating) VALUES
  (1, 1, '点火线圈 G1530-xx', 2, '个', 280.00, 'TAOBAO', 'https://item.taobao.com/item.htm?id=demo1',
    '全新适配 Agilent HP6890 气相色谱仪点火线圈', 280.00, '广州科仪配件专营店', '4.9'),
  (1, 2, '空气滤芯 HP6890', 2, '个', 10.00, 'XIANYU', 'https://2.taobao.com/item.htm?id=demo2',
    'HP6890 空气滤芯 全新拆机件', 10.00, '@修表大叔', '5.0'),
  (2, 1, '1260 泵密封件套装', 4, '套', 320.00, 'TAOBAO', 'https://item.taobao.com/item.htm?id=demo3',
    'Agilent 1260 液相色谱仪 泵密封件 全套', 320.00, '深圳色谱耗材旗舰店', '4.8'),
  (3, 1, '福禄克 F15B+ 数字万用表', 1, '台', 380.00, 'JD', 'https://item.jd.com/demo.html',
    '福禄克 F15B+ 数字万用表 自动量程', 380.00, '京东自营', '4.9');

INSERT INTO purchase_request_approval (request_id, actor_name, actor_role, action, comment) VALUES
  (1, '张工', 'ENGINEER', 'SUBMIT', '紧急采购申请'),
  (1, '李后勤', 'STAFF',   'REVIEW', '已核对配件规格，提交老板审批'),
  (2, '张工', 'ENGINEER', 'SUBMIT', ''),
  (2, '李后勤', 'STAFF',   'REVIEW', '常规备件申请'),
  (3, '张工', 'ENGINEER', 'SUBMIT', '工具损坏'),
  (3, '李后勤', 'STAFF',   'REVIEW', ''),
  (3, '陈总',  'BOSS',    'APPROVE', '同意'),
  (4, '老板',  'BOSS',    'APPROVE', '');

-- Seed task cost data for first task
INSERT INTO task_timesheet (task_id, engineer_id, event_type, event_time, source) VALUES
  (5, 1, 'DEPART',     TIMESTAMPADD(HOUR, -4, CURRENT_TIMESTAMP()), 'APP'),
  (5, 1, 'ARRIVE',     TIMESTAMPADD(HOUR, -3, CURRENT_TIMESTAMP()), 'APP'),
  (5, 1, 'START_WORK', TIMESTAMPADD(HOUR, -3, CURRENT_TIMESTAMP()), 'APP');

INSERT INTO task_expense (task_id, engineer_id, engineer_name, expense_type, amount, occurred_on, approval_status) VALUES
  (5, 1, '张工', 'TOLL', 45.00, CURRENT_DATE(), 'APPROVED'),
  (5, 1, '张工', 'PARKING', 20.00, CURRENT_DATE(), 'APPROVED'),
  (8, 1, '张工', 'FUEL', 80.00, CURRENT_DATE(), 'PENDING');

INSERT INTO task_parts_usage (task_id, parts_id, parts_name, qty, unit_cost, total_cost, cost_owner) VALUES
  (8, 1, '点火线圈 G1530-xx', 1, 265.00, 265.00, 'CONTRACT'),
  (7, 3, '0.22μm 过滤膜',     12, 1.20, 14.40, 'CONTRACT');

INSERT INTO task_cost_summary (task_id, labor_cost, parts_cost_bear, expense_cost, total_cost) VALUES
  (5, 240.00, 0, 65.00, 305.00),
  (8, 120.00, 265.00, 0, 385.00),
  (7, 160.00, 14.40, 0, 174.40);
