package com.rms.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("service_task")
public class ServiceTask {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String taskNo;
    private String taskType;
    private String source;
    private String sourceRef;
    private Long contractId;
    private Long customerId;
    private Long siteId;
    private Long instrumentId;
    private String faultDesc;
    private String priority;
    private LocalDateTime slaArriveDeadline;
    private LocalDateTime slaFixDeadline;
    private LocalDateTime expectedArriveAt;
    private String status;
    private Long primaryEngineerId;
    private Integer isFree;
    private LocalDateTime arrivedAt;
    private LocalDateTime finishedAt;
    private LocalDateTime closedAt;
    private BigDecimal totalCost;
    private Integer rating;
    private String aiIntakeRaw;
    private String aiDiagnosisRaw;
    private String remark;
    private LocalDateTime cancelledAt;
    private String cancelledReason;
    private String quotationStatus;  // DRAFT/SENT/APPROVED/REJECTED
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
