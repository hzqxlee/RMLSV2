package com.rms.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("service_plan")
public class ServicePlan {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long contractId;
    private Long instrumentId;
    private String planType;
    private Integer sequenceInYear;
    private LocalDate plannedDate;
    private String status;
    private Long taskId;
    private Long scheduledEngineerId;
    private LocalDate executionWindowStart;
    private LocalDate executionWindowEnd;
    private String skipReason;
    private LocalDate actualDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
