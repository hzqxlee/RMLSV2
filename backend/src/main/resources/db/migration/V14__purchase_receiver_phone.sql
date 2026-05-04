-- 快递100 实时查询需要发件人或收件人手机（尾号 4 位即可）做校验，顺丰等尤其强制。
ALTER TABLE purchase_request ADD COLUMN receiver_phone VARCHAR(11);
