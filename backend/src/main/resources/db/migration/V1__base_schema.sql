-- RMSV2 Base Schema (H2 MySQL-mode and MySQL 8 compatible subset)
-- Full DDL is in docs/modules/ — this is the bootstrap subset for MVP P0

-- ============ Users & Roles ============
CREATE TABLE sys_user (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  username      VARCHAR(50) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  real_name     VARCHAR(50),
  phone         VARCHAR(20),
  email         VARCHAR(100),
  status        TINYINT NOT NULL DEFAULT 1,
  created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE sys_role (
  id   BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(50) NOT NULL UNIQUE,
  name VARCHAR(50) NOT NULL
);

CREATE TABLE sys_user_role (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id)
);

-- ============ Customer ============
CREATE TABLE customer (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  name             VARCHAR(200) NOT NULL,
  short_name       VARCHAR(80),
  credit_code      VARCHAR(50),
  customer_level   VARCHAR(20),
  industry         VARCHAR(50),
  region           VARCHAR(50),
  region_name      VARCHAR(100),
  address          VARCHAR(300),
  invoice_title    VARCHAR(200),
  invoice_tax_no   VARCHAR(50),
  invoice_bank     VARCHAR(200),
  invoice_account  VARCHAR(50),
  invoice_phone    VARCHAR(20),
  invoice_address  VARCHAR(300),
  remark           TEXT,
  status           TINYINT NOT NULL DEFAULT 1,
  created_by       BIGINT,
  created_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_customer_name ON customer(name);
CREATE INDEX idx_customer_region ON customer(region);

CREATE TABLE customer_contact (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  customer_id BIGINT NOT NULL,
  name        VARCHAR(50) NOT NULL,
  position    VARCHAR(50),
  phone       VARCHAR(20) NOT NULL,
  phone2      VARCHAR(20),
  email       VARCHAR(100),
  wx_openid   VARCHAR(100),
  is_primary  TINYINT NOT NULL DEFAULT 0,
  can_approve TINYINT NOT NULL DEFAULT 0,
  status      TINYINT NOT NULL DEFAULT 1,
  created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_contact_customer ON customer_contact(customer_id);

CREATE TABLE customer_site (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  customer_id BIGINT NOT NULL,
  name        VARCHAR(100) NOT NULL,
  code        VARCHAR(30),
  address     VARCHAR(300) NOT NULL,
  lng         DECIMAL(10,6),
  lat         DECIMAL(10,6),
  contact_id  BIGINT,
  access_note TEXT,
  floor       VARCHAR(20),
  status      TINYINT NOT NULL DEFAULT 1,
  created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_site_customer ON customer_site(customer_id);

-- ============ Instrument & Model ============
CREATE TABLE instrument_model (
  id                 BIGINT PRIMARY KEY AUTO_INCREMENT,
  brand              VARCHAR(100) NOT NULL,
  model              VARCHAR(100) NOT NULL,
  category           VARCHAR(50) NOT NULL,
  display_name       VARCHAR(200),
  recommended_inspection_freq INT,
  recommended_pm_freq INT,
  typical_fault_tags TEXT,
  avg_repair_hours   DECIMAL(5,2),
  avg_repair_cost    DECIMAL(10,2),
  created_at         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_brand_model UNIQUE (brand, model)
);

CREATE TABLE instrument (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  qr_code          VARCHAR(64) NOT NULL UNIQUE,
  customer_id      BIGINT NOT NULL,
  site_id          BIGINT,
  brand            VARCHAR(100) NOT NULL,
  model            VARCHAR(100) NOT NULL,
  model_master_id  BIGINT,
  serial_no        VARCHAR(100),
  category         VARCHAR(50) NOT NULL,
  asset_no         VARCHAR(100),
  manufacture_date DATE,
  purchase_date    DATE,
  warranty_status  VARCHAR(20),
  current_contract_id BIGINT,
  health_score     INT NOT NULL DEFAULT 100,
  health_updated_at TIMESTAMP,
  last_service_at  TIMESTAMP,
  total_repairs    INT NOT NULL DEFAULT 0,
  total_inspections INT NOT NULL DEFAULT 0,
  total_pms        INT NOT NULL DEFAULT 0,
  qr_printed       TINYINT NOT NULL DEFAULT 0,
  qr_printed_at    TIMESTAMP,
  status           TINYINT NOT NULL DEFAULT 1,
  remark           TEXT,
  created_by       BIGINT,
  created_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_inst_customer ON instrument(customer_id);
CREATE INDEX idx_inst_site ON instrument(site_id);
CREATE INDEX idx_inst_brand_model ON instrument(brand, model);

-- ============ Contract ============
CREATE TABLE contract (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_no     VARCHAR(50) NOT NULL UNIQUE,
  customer_id     BIGINT NOT NULL,
  contract_type   VARCHAR(20) NOT NULL,
  start_date      DATE NOT NULL,
  end_date        DATE NOT NULL,
  amount          DECIMAL(14,2) NOT NULL,
  payment_terms   VARCHAR(200),
  status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  report_cycle    VARCHAR(20) NOT NULL DEFAULT 'QUARTERLY',
  signed_date     DATE,
  signed_file_url VARCHAR(500),
  remark          TEXT,
  created_by      BIGINT,
  approved_by     BIGINT,
  approved_at     TIMESTAMP,
  created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_contract_customer ON contract(customer_id);
CREATE INDEX idx_contract_type_status ON contract(contract_type, status);

CREATE TABLE contract_instrument (
  id                 BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id        BIGINT NOT NULL,
  instrument_id      BIGINT NOT NULL,
  inspection_freq    INT,
  pm_freq            INT,
  parts_policy       VARCHAR(20) NOT NULL DEFAULT 'FULL',
  parts_limit_amount DECIMAL(14,2),
  remark             TEXT,
  CONSTRAINT uk_contract_inst UNIQUE (contract_id, instrument_id)
);

CREATE TABLE contract_sla (
  id             BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract_id    BIGINT NOT NULL,
  priority       VARCHAR(20) NOT NULL,
  response_hours INT NOT NULL,
  arrive_hours   INT NOT NULL,
  fix_hours      INT NOT NULL,
  penalty_rule   VARCHAR(200)
);
