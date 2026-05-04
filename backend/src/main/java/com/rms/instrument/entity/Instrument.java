package com.rms.instrument.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("instrument")
public class Instrument {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String qrCode;
    private Long customerId;
    private Long siteId;
    private String brand;
    private String model;
    private Long modelMasterId;
    private String serialNo;
    private String category;
    private String assetNo;
    private String instrumentName;
    private String accessories;
    private String serviceScope;
    private String excludeConsumables;
    private LocalDate manufactureDate;
    private LocalDate purchaseDate;
    private String warrantyStatus;
    private Long currentContractId;
    private Integer healthScore;
    private LocalDateTime healthUpdatedAt;
    private LocalDateTime lastServiceAt;
    private Integer totalRepairs;
    private Integer totalInspections;
    private Integer totalPms;
    private Integer qrPrinted;
    private LocalDateTime qrPrintedAt;

    private Integer status;

    private String remark;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
