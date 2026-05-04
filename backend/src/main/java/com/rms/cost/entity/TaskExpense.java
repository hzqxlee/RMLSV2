package com.rms.cost.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("task_expense")
public class TaskExpense {
    @TableId(type = IdType.AUTO) private Long id;
    private Long taskId;
    private Long engineerId;
    private String engineerName;
    private String expenseType;
    private BigDecimal amount;
    private LocalDate occurredOn;
    private String invoiceUrl;
    private String approvalStatus;
    private Long approverId;
    private LocalDateTime approvedAt;
    private String rejectReason;
    private String remark;
    private LocalDateTime createdAt;
}
