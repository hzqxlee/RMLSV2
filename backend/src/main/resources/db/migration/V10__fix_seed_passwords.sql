-- V2 种子里的 BCrypt 实际是 "password" 的 hash（注释和事实不符）
-- 这里把 boss / staff1 / eng1 的密码修正为 BCrypt("123456")
UPDATE sys_user
SET password_hash = '$2b$10$nycHK5tK5.zrdAYXBDhtsu1r237diP1x4KbTnFoL6g4XZFmd5Dk9i'
WHERE username IN ('boss', 'staff1', 'eng1');
