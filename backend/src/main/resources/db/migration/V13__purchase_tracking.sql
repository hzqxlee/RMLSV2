-- 采购单增加快递单号和承运商信息，用于"开始采购"后录入物流以便全员查件。
ALTER TABLE purchase_request ADD COLUMN courier_company VARCHAR(30);
ALTER TABLE purchase_request ADD COLUMN tracking_no VARCHAR(50);
ALTER TABLE purchase_request ADD COLUMN shipped_at TIMESTAMP NULL;
