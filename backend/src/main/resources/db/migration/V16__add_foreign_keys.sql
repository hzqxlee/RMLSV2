-- V16:给核心业务关系加 FOREIGN KEY 约束。
-- 之前所有 *_id 列都只有索引没有约束,客户被误删会悬空大量 contact/site/instrument/task。
--
-- 策略(ON DELETE):
--   CASCADE   → 子数据没父数据毫无意义,跟着删(site/contact/task 的子记录)
--   RESTRICT  → 阻止删除父数据,业务需要先清理(合同/应收/重要任务)
--   SET NULL  → 父数据消失不影响子数据本身(可空引用,历史账本)
--
-- 每条 ALTER 前先做一次孤儿清理,避免老数据违反约束时 ALTER 失败。
-- 本迁移幂等性依赖 Flyway 的 applied-once 保证;若中途失败,需手工 repair。

-- ============ 客户层级 ============
DELETE FROM customer_site WHERE customer_id NOT IN (SELECT id FROM customer);
ALTER TABLE customer_site ADD CONSTRAINT fk_site_customer
  FOREIGN KEY (customer_id) REFERENCES customer(id) ON DELETE CASCADE;

DELETE FROM customer_contact WHERE customer_id NOT IN (SELECT id FROM customer);
ALTER TABLE customer_contact ADD CONSTRAINT fk_contact_customer
  FOREIGN KEY (customer_id) REFERENCES customer(id) ON DELETE CASCADE;

-- ============ 合同 / 仪器 ============
DELETE FROM contract WHERE customer_id NOT IN (SELECT id FROM customer);
ALTER TABLE contract ADD CONSTRAINT fk_contract_customer
  FOREIGN KEY (customer_id) REFERENCES customer(id) ON DELETE RESTRICT;

UPDATE instrument SET site_id = NULL
  WHERE site_id IS NOT NULL AND site_id NOT IN (SELECT id FROM customer_site);
DELETE FROM instrument WHERE customer_id NOT IN (SELECT id FROM customer);
ALTER TABLE instrument ADD CONSTRAINT fk_instrument_customer
  FOREIGN KEY (customer_id) REFERENCES customer(id) ON DELETE RESTRICT;
ALTER TABLE instrument ADD CONSTRAINT fk_instrument_site
  FOREIGN KEY (site_id) REFERENCES customer_site(id) ON DELETE SET NULL;

-- ============ 服务任务 ============
UPDATE service_task SET contract_id = NULL
  WHERE contract_id IS NOT NULL AND contract_id NOT IN (SELECT id FROM contract);
UPDATE service_task SET instrument_id = NULL
  WHERE instrument_id IS NOT NULL AND instrument_id NOT IN (SELECT id FROM instrument);
UPDATE service_task SET primary_engineer_id = NULL
  WHERE primary_engineer_id IS NOT NULL AND primary_engineer_id NOT IN (SELECT id FROM engineer);
DELETE FROM service_task WHERE customer_id NOT IN (SELECT id FROM customer);
ALTER TABLE service_task ADD CONSTRAINT fk_task_customer
  FOREIGN KEY (customer_id) REFERENCES customer(id) ON DELETE RESTRICT;
ALTER TABLE service_task ADD CONSTRAINT fk_task_contract
  FOREIGN KEY (contract_id) REFERENCES contract(id) ON DELETE SET NULL;
ALTER TABLE service_task ADD CONSTRAINT fk_task_instrument
  FOREIGN KEY (instrument_id) REFERENCES instrument(id) ON DELETE SET NULL;
ALTER TABLE service_task ADD CONSTRAINT fk_task_engineer
  FOREIGN KEY (primary_engineer_id) REFERENCES engineer(id) ON DELETE SET NULL;

-- ============ 任务成本账本 ============
DELETE FROM task_engineer WHERE task_id NOT IN (SELECT id FROM service_task);
DELETE FROM task_engineer WHERE engineer_id NOT IN (SELECT id FROM engineer);
ALTER TABLE task_engineer ADD CONSTRAINT fk_task_engineer_task
  FOREIGN KEY (task_id) REFERENCES service_task(id) ON DELETE CASCADE;
ALTER TABLE task_engineer ADD CONSTRAINT fk_task_engineer_engineer
  FOREIGN KEY (engineer_id) REFERENCES engineer(id) ON DELETE RESTRICT;

DELETE FROM task_timesheet WHERE task_id NOT IN (SELECT id FROM service_task);
ALTER TABLE task_timesheet ADD CONSTRAINT fk_timesheet_task
  FOREIGN KEY (task_id) REFERENCES service_task(id) ON DELETE CASCADE;

DELETE FROM task_expense WHERE task_id NOT IN (SELECT id FROM service_task);
ALTER TABLE task_expense ADD CONSTRAINT fk_expense_task
  FOREIGN KEY (task_id) REFERENCES service_task(id) ON DELETE CASCADE;

DELETE FROM task_parts_usage WHERE task_id NOT IN (SELECT id FROM service_task);
ALTER TABLE task_parts_usage ADD CONSTRAINT fk_parts_usage_task
  FOREIGN KEY (task_id) REFERENCES service_task(id) ON DELETE CASCADE;

DELETE FROM task_cost_summary WHERE task_id NOT IN (SELECT id FROM service_task);
ALTER TABLE task_cost_summary ADD CONSTRAINT fk_cost_summary_task
  FOREIGN KEY (task_id) REFERENCES service_task(id) ON DELETE CASCADE;

-- ============ 库存 ============
UPDATE inventory_flow SET task_id = NULL
  WHERE task_id IS NOT NULL AND task_id NOT IN (SELECT id FROM service_task);
ALTER TABLE inventory_flow ADD CONSTRAINT fk_flow_task
  FOREIGN KEY (task_id) REFERENCES service_task(id) ON DELETE SET NULL;

-- ============ 系统用户与角色 ============
DELETE FROM sys_user_role WHERE user_id NOT IN (SELECT id FROM sys_user);
DELETE FROM sys_user_role WHERE role_id NOT IN (SELECT id FROM sys_role);
ALTER TABLE sys_user_role ADD CONSTRAINT fk_user_role_user
  FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE;
ALTER TABLE sys_user_role ADD CONSTRAINT fk_user_role_role
  FOREIGN KEY (role_id) REFERENCES sys_role(id) ON DELETE CASCADE;

UPDATE engineer SET user_id = NULL
  WHERE user_id IS NOT NULL AND user_id NOT IN (SELECT id FROM sys_user);
ALTER TABLE engineer ADD CONSTRAINT fk_engineer_user
  FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE SET NULL;

-- ============ 财务 ============
DELETE FROM invoice WHERE customer_id NOT IN (SELECT id FROM customer);
ALTER TABLE invoice ADD CONSTRAINT fk_invoice_customer
  FOREIGN KEY (customer_id) REFERENCES customer(id) ON DELETE RESTRICT;

DELETE FROM payment WHERE customer_id NOT IN (SELECT id FROM customer);
ALTER TABLE payment ADD CONSTRAINT fk_payment_customer
  FOREIGN KEY (customer_id) REFERENCES customer(id) ON DELETE RESTRICT;
