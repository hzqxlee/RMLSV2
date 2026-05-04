package com.rms.cost.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("task_parts_usage")
public class TaskPartsUsage {
    @TableId(type = IdType.AUTO) private Long id;
    private Long taskId;
    private Long partsId;
    private String partsName;
    private BigDecimal qty;
    private BigDecimal unitCost;
    private BigDecimal totalCost;
    private String costOwner;
    private String remark;
    private LocalDateTime usedAt;
}
