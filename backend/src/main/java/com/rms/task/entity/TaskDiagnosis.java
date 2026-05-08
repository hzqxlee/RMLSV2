package com.rms.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("task_diagnosis")
public class TaskDiagnosis {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private String symptom;
    private String aiSuggestion;
    private Integer aiUsed;
    @JsonAlias("rootCause")
    private String finalCause;
    private String solution;
    @JsonAlias("riskNote")
    private String recurrenceRisk;
    private Long diagnosedBy;
    private LocalDateTime diagnosedAt;
    private LocalDateTime createdAt;
}
