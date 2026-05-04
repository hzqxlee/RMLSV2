package com.rms.instrument.dto;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class InstrumentListVO {
    private Long id;
    private String qrCode;
    private Long customerId;
    private String customerName;
    private String customerShortName;
    private Long siteId;
    private String siteName;
    private String brand;
    private String model;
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
    private Integer totalRepairs;
    private Integer totalInspections;
    private Integer totalPms;
    private Integer qrPrinted;
    private LocalDateTime qrPrintedAt;
    private Integer status;
    private String remark;
    private LocalDateTime createdAt;
}
