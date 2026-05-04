package com.rms.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("contract")
public class Contract {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String contractNo;
    private Long customerId;
    private String contractType;
    private Long templateId;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal amount;
    private String paymentTerms;
    private String status;
    private String reportCycle;
    /** 维修质保期（月）。仅 REPAIR 合同使用，允许 1/2/3/6/9/12/18/24/36。 */
    private Integer warrantyMonths;
    private LocalDate signedDate;
    private String signedFileUrl;
    private String remark;
    private Long createdBy;
    private Long approvedBy;
    private LocalDateTime approvedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
