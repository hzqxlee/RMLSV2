package com.rms.report.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("task_report")
public class TaskReport {
    @TableId(type = IdType.AUTO) private Long id;
    private Long taskId;
    private String reportType;
    private String title;
    private String contentMd;
    private String pdfUrl;
    private Integer version;
    private LocalDateTime generatedAt;
    private LocalDateTime sentAt;
    private LocalDateTime editedAt;
    private Integer tokens;
    private Integer latencyMs;
}
