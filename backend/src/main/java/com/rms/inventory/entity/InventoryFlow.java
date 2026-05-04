package com.rms.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("inventory_flow")
public class InventoryFlow {
    @TableId(type = IdType.AUTO) private Long id;
    private String itemType;
    private Long itemId;
    private String flowType;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private BigDecimal totalAmount;
    private String warehouse;
    private String refType;
    private Long purchaseRequestId;
    private Long taskId;
    private String costOwner;
    private Long operatorId;
    private String operatorName;
    private String remark;
    private LocalDateTime createdAt;
}
