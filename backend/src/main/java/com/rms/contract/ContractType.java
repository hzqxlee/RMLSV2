package com.rms.contract;

/**
 * 合同业务线枚举。对应 contract.contract_type 列的 VARCHAR(20) 值。
 * 数据库里还是字符串,不直接用 enum 类型(保持 H2/MySQL 兼容 + 迁移不破坏)。
 * Java 代码比较合同类型时用这里的常量,避免 "AMC".equals(...) 满天飞。
 */
public final class ContractType {
    private ContractType() {}
    public static final String AMC = "AMC";
    public static final String REPAIR = "REPAIR";
    public static final String RELOCATION = "RELOCATION";

    public static boolean isAmc(String t) { return AMC.equals(t); }
    public static boolean isRepair(String t) { return REPAIR.equals(t); }
    public static boolean isRelocation(String t) { return RELOCATION.equals(t); }
}
