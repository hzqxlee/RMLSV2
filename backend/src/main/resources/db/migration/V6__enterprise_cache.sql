-- 企业工商信息查询缓存（天眼查等外部数据源）
-- keyword 唯一：输入完全相同的字串命中同一条缓存
-- credit_code 为空 = 负缓存（上次查询无结果，避免重复烧 API 额度）
CREATE TABLE enterprise_cache (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  keyword         VARCHAR(255) NOT NULL,
  name            VARCHAR(255),
  credit_code     VARCHAR(32),
  legal_person    VARCHAR(64),
  reg_status      VARCHAR(32),
  reg_location    VARCHAR(500),
  reg_capital     VARCHAR(64),
  estiblish_time  VARCHAR(32),
  city            VARCHAR(64),
  district        VARCHAR(64),
  district_code   VARCHAR(16),
  business_scope  TEXT,
  industry        VARCHAR(64),
  source          VARCHAR(20) DEFAULT 'TIANYANCHA',
  hit_count       INT DEFAULT 1,
  created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_enterprise_cache_keyword (keyword),
  KEY idx_enterprise_cache_credit_code (credit_code),
  KEY idx_enterprise_cache_name (name)
);
