package com.rms.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("purchase_request_approval")
public class PurchaseApproval {
    @TableId(type = IdType.AUTO) private Long id;
    private Long requestId;
    private Long actorId;
    private String actorName;
    private String actorRole;
    private String action;
    private String comment;
    private LocalDateTime actedAt;
}
