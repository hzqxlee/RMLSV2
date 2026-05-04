-- 维修合同的维修质保期（单位：月）。AMC/RELOCATION 合同此字段可为空。
-- 允许值：1, 2, 3, 6, 9, 12, 18, 24, 36
ALTER TABLE contract ADD COLUMN warranty_months INT;

-- 种子的 AMC 合同不填；若未来手动建 REPAIR 合同则需要传
-- 默认保留 NULL，CoverageService 在读取时用 6 兜底
