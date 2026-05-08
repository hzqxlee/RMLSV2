package com.rms.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("task_quotation")
public class TaskQuotation {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private String quoteNo;
    private String itemsJson;
    private BigDecimal laborAmount;
    private BigDecimal partsAmount;
    private BigDecimal expenseAmount;
    private BigDecimal taxRate;
    private BigDecimal totalAmount;
    private Integer validDays;
    private String status;            // DRAFT/SENT/CUSTOMER_APPROVED/REJECTED
    private Long internalApprovedBy;
    private LocalDateTime internalApprovedAt;
    private String customerConfirmedBy;
    private LocalDateTime customerConfirmedAt;
    private String fileUrl;
    private String remark;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
