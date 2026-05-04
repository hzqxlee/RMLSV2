package com.rms.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("invoice")
public class Invoice {
    @TableId(type = IdType.AUTO) private Long id;
    private String invoiceNo;
    private Long customerId;
    private String customerName;
    private Long contractId;
    private Long taskId;
    private String invoiceType;
    private BigDecimal amount;
    private BigDecimal taxRate;
    private BigDecimal taxAmount;
    private BigDecimal totalAmount;
    private String items;
    private String status;
    private LocalDate issuedDate;
    private String fileUrl;
    private String remark;
    private LocalDateTime createdAt;
}
