package com.rms.task.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class TaskListVO {
    private Long id;
    private String taskNo;
    private String taskType;
    private String source;
    private String priority;
    private String status;
    private String faultDesc;
    private Integer isFree;

    private Long customerId;
    private String customerName;
    private Long instrumentId;
    private String instrumentLabel;
    private Long contractId;
    private String contractNo;
    private Long primaryEngineerId;
    private String primaryEngineerName;

    private LocalDateTime slaArriveDeadline;
    private LocalDateTime expectedArriveAt;
    private LocalDateTime createdAt;
    private BigDecimal totalCost;
}
