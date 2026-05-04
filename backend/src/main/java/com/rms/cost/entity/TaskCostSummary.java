package com.rms.cost.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("task_cost_summary")
public class TaskCostSummary {
    @TableId(value = "task_id", type = IdType.INPUT) private Long taskId;
    private BigDecimal laborCost;
    private BigDecimal partsCostBear;
    private BigDecimal partsCostBillable;
    private BigDecimal expenseCost;
    private BigDecimal totalCost;
    private BigDecimal revenue;
    private BigDecimal grossProfit;
    private BigDecimal totalHours;
    private Integer engineerCount;
    private LocalDateTime updatedAt;
}
