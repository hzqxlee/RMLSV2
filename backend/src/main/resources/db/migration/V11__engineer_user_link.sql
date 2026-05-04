-- 把 engineer 跟 sys_user 按 real_name 绑定（种子 eng1 → engineer "张工"）
-- 生产部署时工程师账号由 HR 在系统里录入，会直接带 user_id
UPDATE engineer e
SET user_id = (SELECT id FROM sys_user u WHERE u.real_name = e.real_name LIMIT 1)
WHERE e.user_id IS NULL;
