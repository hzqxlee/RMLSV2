-- V20: Service plan engine enhancement (execution window, skip, reschedule)

-- 1. service_plan 增加字段
ALTER TABLE service_plan ADD COLUMN execution_window_start DATE;
ALTER TABLE service_plan ADD COLUMN execution_window_end DATE;
ALTER TABLE service_plan ADD COLUMN skip_reason VARCHAR(500);
ALTER TABLE service_plan ADD COLUMN actual_date DATE;
ALTER TABLE service_plan ADD COLUMN updated_at DATETIME;

-- 2. 回填现有数据的窗口（±15 天）
UPDATE service_plan SET
  execution_window_start = TIMESTAMPADD(DAY, -15, planned_date),
  execution_window_end = TIMESTAMPADD(DAY, 15, planned_date)
WHERE execution_window_start IS NULL;

-- 3. 增加索引
CREATE INDEX idx_plan_engineer ON service_plan(scheduled_engineer_id, planned_date);
CREATE INDEX idx_plan_window ON service_plan(execution_window_start, execution_window_end, status);
