package com.rms.task.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("task_acceptance")
public class TaskAcceptance {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long taskId;
    @JsonAlias("signerName")
    private String customerSignerName;
    @JsonAlias("signerPhone")
    private String customerSignerPhone;
    private String signatureUrl;
    private String signatureMode;     // ONSITE/REMOTE
    private LocalDateTime signedAt;
    private Integer rating;
    private String comment;
    private String reportUrl;
    private LocalDateTime reportGeneratedAt;
    private LocalDateTime createdAt;
}
