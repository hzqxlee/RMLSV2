package com.rms.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("payment")
public class Payment {
    @TableId(type = IdType.AUTO) private Long id;
    private Long customerId;
    private String customerName;
    private Long contractId;
    private Long invoiceId;
    private BigDecimal amount;
    private LocalDate paidDate;
    private String method;
    private String voucherNo;
    private String voucherUrl;
    private String remark;
    private LocalDateTime createdAt;
}
