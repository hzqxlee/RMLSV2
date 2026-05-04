ALTER TABLE contract_instrument ADD COLUMN instrument_name VARCHAR(100);
ALTER TABLE contract_instrument ADD COLUMN brand VARCHAR(50);
ALTER TABLE contract_instrument ADD COLUMN model VARCHAR(100);
ALTER TABLE contract_instrument ADD COLUMN serial_no VARCHAR(100);
ALTER TABLE contract_instrument ADD COLUMN inspection_req VARCHAR(500);
ALTER TABLE contract_instrument ADD COLUMN inspection_2_freq INTEGER;
ALTER TABLE contract_instrument ADD COLUMN inspection_2_req VARCHAR(500);
ALTER TABLE contract_instrument ADD COLUMN pm_req VARCHAR(500);
