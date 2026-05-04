-- 乙方（我方）公司信息——用于合同 Word 初稿生成
INSERT INTO sys_param (param_key, param_value, value_type, description) VALUES
  ('party_b.name',          '', 'STRING', '乙方公司全称（我方，合同里的"乙方"）'),
  ('party_b.credit_code',   '', 'STRING', '乙方统一社会信用代码'),
  ('party_b.address',       '', 'STRING', '乙方注册地址'),
  ('party_b.legal_person',  '', 'STRING', '乙方法定代表人姓名'),
  ('party_b.contact_phone', '', 'STRING', '乙方联系电话'),
  ('party_b.bank_info',     '', 'STRING', '乙方开户行与账号（用于发票/付款）');
