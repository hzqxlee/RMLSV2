package com.rms.cost.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("task_timesheet")
public class TaskTimesheet {
    @TableId(type = IdType.AUTO) private Long id;
    private Long taskId;
    private Long engineerId;
    private String eventType;
    private LocalDateTime eventTime;
    private BigDecimal lng;
    private BigDecimal lat;
    private String source;
    private String note;
    private java.math.BigDecimal accuracyMeters;
    private String photoUrl;
    private LocalDateTime createdAt;
}
