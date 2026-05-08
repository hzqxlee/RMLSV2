package com.rms.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("task_worklog")
public class TaskWorklog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    private String logType;    // PHOTO/VIDEO/TEXT/CHECKIN
    private String content;
    private String fileUrl;
    private Long fileSize;
    private Integer duration;  // 视频/语音秒数
    private BigDecimal lng;
    private BigDecimal lat;
    private Long createdBy;
    private LocalDateTime createdAt;
}
