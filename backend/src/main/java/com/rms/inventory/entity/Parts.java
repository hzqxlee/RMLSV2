package com.rms.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("parts")
public class Parts {
    @TableId(type = IdType.AUTO) private Long id;
    private String sku;
    private String name;
    private String brand;
    private String category;
    private String spec;
    private String unit;
    private Integer safetyStock;
    private BigDecimal avgPrice;
    private String remark;
    private Integer status;
    private LocalDateTime createdAt;
}
