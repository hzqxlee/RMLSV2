package com.rms.customer.dto;

import lombok.Data;

@Data
public class CustomerListItemVO {
    private Long id;
    private String name;
    private String shortName;
    private String region;
    private String regionName;
    private String industry;
    private Integer instrumentCount;
    /** AMC 在保：ACTIVE + 在有效期的 AMC 合同覆盖的去重仪器数。 */
    private Integer inWarrantyCount;
    /** 维修质保：最近一单 VERIFIED/CLOSED 任务完工日 + 合同 warranty_months 仍 ≥ 今天；与 AMC 互斥。 */
    private Integer repairWarrantyCount;
    /** 过保：总数 − AMC 在保 − 维修质保。 */
    private Integer overdueCount;
    private Integer activeContractCount;
}
