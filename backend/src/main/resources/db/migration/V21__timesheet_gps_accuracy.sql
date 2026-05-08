-- V21: Add GPS accuracy and photo URL to task_timesheet for check-in system
ALTER TABLE task_timesheet ADD COLUMN accuracy_meters DECIMAL(8,2);
ALTER TABLE task_timesheet ADD COLUMN photo_url VARCHAR(500);
