package com.rms.knowledge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("knowledge_doc")
public class KnowledgeDoc {
    @TableId(type = IdType.AUTO) private Long id;
    private String docType;
    private String title;
    private String brand;
    private String model;
    private String category;
    private String faultTags;
    private String content;
    private String summary;
    private String fileUrl;
    private Long sourceTaskId;
    private String sourceEngineerName;
    private Integer qualityScore;
    private Integer isFeatured;
    private Integer usageCount;
    private String verifiedBy;
    private LocalDateTime verifiedAt;
    private Integer indexed;
    private Integer status;
    private LocalDateTime createdAt;
}
