-- 采购闭环：付款、发票、到货/入库备注。
ALTER TABLE purchase_request ADD COLUMN paid_amount DECIMAL(14,2);
ALTER TABLE purchase_request ADD COLUMN payment_method VARCHAR(30);
ALTER TABLE purchase_request ADD COLUMN payment_no VARCHAR(100);
ALTER TABLE purchase_request ADD COLUMN paid_at TIMESTAMP NULL;
ALTER TABLE purchase_request ADD COLUMN payment_remark TEXT;

ALTER TABLE purchase_request ADD COLUMN invoice_no VARCHAR(100);
ALTER TABLE purchase_request ADD COLUMN invoice_amount DECIMAL(14,2);
ALTER TABLE purchase_request ADD COLUMN invoice_file_url VARCHAR(500);
ALTER TABLE purchase_request ADD COLUMN invoiced_at TIMESTAMP NULL;

ALTER TABLE purchase_request ADD COLUMN arrived_remark TEXT;
ALTER TABLE purchase_request ADD COLUMN stock_remark TEXT;
