-- V15:补齐几个查询热点列上缺失的索引。
-- H2 和 MySQL 都支持这种标准 CREATE INDEX 语法。
-- 若未来要下线某个索引,再补 DROP INDEX 放到新的迁移。

-- HIGH 热:ServiceTaskService.currentEngineerIdIfEngineerOnly() 每次请求都走 engineer.user_id
CREATE INDEX idx_engineer_user_id ON engineer(user_id);

-- 反向查询"工程师做过的任务":原先只有 (task_id, engineer_id) 唯一键,按 engineer_id 单独查要扫表
CREATE INDEX idx_task_engineer_engineer ON task_engineer(engineer_id);

-- 按 status 分桶查询:合同列表按"待审批/已生效/已到期"筛,发票按"草稿/已开票"筛
CREATE INDEX idx_contract_status ON contract(status);
CREATE INDEX idx_invoice_status ON invoice(status);
