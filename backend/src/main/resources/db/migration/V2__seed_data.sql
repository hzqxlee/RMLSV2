-- Seed data

-- Roles
INSERT INTO sys_role (code, name) VALUES ('BOSS', '老板'), ('STAFF', '后勤'), ('ENGINEER', '工程师'), ('CUSTOMER', '客户');

-- Users (password = '123456' bcrypt)
INSERT INTO sys_user (username, password_hash, real_name, phone, email) VALUES
  ('boss', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', '陈总', '13800000001', 'boss@rms.local'),
  ('staff1', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', '李后勤', '13800000002', 'staff@rms.local'),
  ('eng1', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', '张工', '13800000003', 'zhang@rms.local');

INSERT INTO sys_user_role (user_id, role_id) VALUES (1, 1), (2, 2), (3, 3);

-- Instrument Models
INSERT INTO instrument_model (brand, model, category, display_name, recommended_inspection_freq, recommended_pm_freq) VALUES
  ('Agilent', 'HP6890', '色谱-气相', 'Agilent HP6890 气相色谱仪', 4, 1),
  ('Agilent', '1260', '色谱-液相', 'Agilent 1260 液相色谱仪', 4, 1),
  ('Shimadzu', 'GC-2010', '色谱-气相', 'Shimadzu GC-2010 气相色谱仪', 4, 1),
  ('Mettler', 'XS205', '天平', 'Mettler XS205 电子天平', 2, 1),
  ('Thermo', 'iCAP 7400', '光谱', 'Thermo iCAP 7400 ICP-OES', 4, 1),
  ('Waters', 'Xevo TQ-S', '质谱', 'Waters Xevo TQ-S 三重四极杆质谱', 4, 1),
  ('PerkinElmer', 'Lambda 750', '光谱', 'PerkinElmer Lambda 750 紫外可见光谱', 2, 1),
  ('Bruker', 'TENSOR II', '光谱', 'Bruker TENSOR II 傅里叶红外', 2, 1);

-- Customers
INSERT INTO customer (name, short_name, credit_code, customer_level, industry, region, region_name, address, invoice_title) VALUES
  ('广东省XX质检院', '省质检院', '12440000MB1E23456X', 'PROVINCE', 'INSPECTION', '440100', '广州', '广州市科学大道 1 号', '广东省XX质检院'),
  ('广州疾控中心', '广州疾控', '12440100MB1E11111X', 'CITY', 'CDC', '440100', '广州', '广州市白云区 xxx', '广州疾控中心'),
  ('东莞市计量所', '东莞计量', '12441900MB1E22222X', 'CITY', 'METROLOGY', '441900', '东莞', '东莞市南城区 xxx', '东莞市计量所'),
  ('佛山农科所', '佛山农科', '12440600MB1E33333X', 'CITY', 'AGRI', '440600', '佛山', '佛山市顺德区 xxx', '佛山农科所'),
  ('深圳市第一医院', '深圳一院', '12440300MB1E44444X', 'CITY', 'HOSPITAL', '440300', '深圳', '深圳市福田区 xxx', '深圳市第一医院');

-- Sites
INSERT INTO customer_site (customer_id, name, address) VALUES
  (1, '一楼色谱室', '广州市科学大道 1 号主楼一楼'),
  (1, '二楼液相室', '广州市科学大道 1 号主楼二楼'),
  (1, '天平室', '广州市科学大道 1 号主楼三楼'),
  (2, '理化所', '广州市白云区 xxx 理化楼'),
  (3, '化学分析室', '东莞市南城区 xxx'),
  (4, '中心实验室', '佛山市顺德区 xxx'),
  (5, '检验科', '深圳市福田区 xxx');

-- Contacts
INSERT INTO customer_contact (customer_id, name, position, phone, is_primary) VALUES
  (1, '李主任', '设备主任', '13800000101', 1),
  (1, '王工', '实验员', '13800000102', 0),
  (2, '赵老师', '科长', '13800000201', 1),
  (3, '孙博士', '主任', '13800000301', 1),
  (4, '周主管', '主管', '13800000401', 1),
  (5, '钱主任', '检验科主任', '13800000501', 1);

-- Instruments
INSERT INTO instrument (qr_code, customer_id, site_id, brand, model, model_master_id, serial_no, category, asset_no, health_score, qr_printed) VALUES
  ('RMS-7F3A2B1C', 1, 1, 'Agilent', 'HP6890', 1, 'CN12345678', '色谱-气相', 'QJY-GC-001', 75, 1),
  ('RMS-8E4B3C2D', 1, 2, 'Agilent', '1260', 2, 'DE98765432', '色谱-液相', 'QJY-HPLC-001', 68, 1),
  ('RMS-9F5C4D3E', 1, 3, 'Mettler', 'XS205', 4, 'B123456', '天平', 'QJY-TP-001', 95, 1),
  ('RMS-A06D5E4F', 1, 1, 'Shimadzu', 'GC-2010', 3, 'SH2019-008', '色谱-气相', 'QJY-GC-002', 55, 0),
  ('RMS-B17E6F5A', 2, 4, 'Agilent', '1260', 2, 'DE11223344', '色谱-液相', 'CDC-HPLC-001', 92, 1),
  ('RMS-C28F7A6B', 2, 4, 'Mettler', 'XS205', 4, 'B789012', '天平', 'CDC-TP-001', 90, 1),
  ('RMS-D39A8B7C', 4, 6, 'Agilent', 'HP6890', 1, 'CN23456789', '色谱-气相', 'NKS-GC-001', 62, 1);

-- Contracts
INSERT INTO contract (contract_no, customer_id, contract_type, start_date, end_date, amount, status, report_cycle) VALUES
  ('HT202604-0012', 1, 'AMC', '2026-01-01', '2026-12-31', 480000.00, 'ACTIVE', 'QUARTERLY'),
  ('HT202604-0021', 2, 'AMC', '2026-02-01', '2027-01-31', 220000.00, 'ACTIVE', 'QUARTERLY'),
  ('HT202604-0007', 3, 'AMC', '2026-01-01', '2026-12-31', 260000.00, 'ACTIVE', 'QUARTERLY'),
  ('HT202604-0018', 4, 'AMC', '2025-08-01', '2026-07-31', 165000.00, 'ACTIVE', 'QUARTERLY'),
  ('HT202604-0025', 5, 'AMC', '2026-01-01', '2026-12-31', 380000.00, 'ACTIVE', 'QUARTERLY');

-- Contract - Instrument links
INSERT INTO contract_instrument (contract_id, instrument_id, inspection_freq, pm_freq, parts_policy) VALUES
  (1, 1, 4, 1, 'FULL'),
  (1, 2, 4, 1, 'FULL'),
  (1, 3, 2, 1, 'FULL'),
  (2, 5, 4, 1, 'FULL'),
  (2, 6, 2, 1, 'FULL'),
  (4, 7, 4, 1, 'FULL');

-- SLA
INSERT INTO contract_sla (contract_id, priority, response_hours, arrive_hours, fix_hours) VALUES
  (1, 'NORMAL', 4, 24, 72), (1, 'URGENT', 2, 8, 24), (1, 'CRITICAL', 1, 4, 12),
  (2, 'NORMAL', 4, 24, 72), (2, 'URGENT', 2, 8, 24),
  (3, 'NORMAL', 8, 48, 120),
  (4, 'NORMAL', 4, 24, 72), (4, 'URGENT', 2, 8, 24),
  (5, 'NORMAL', 2, 8, 24), (5, 'URGENT', 1, 4, 12), (5, 'CRITICAL', 1, 2, 8);
