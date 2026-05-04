package com.rms.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("customer_site")
public class CustomerSite {
    @TableId(type = IdType.AUTO) private Long id;
    private Long customerId;
    private String name;
    private String code;
    private String address;
    private BigDecimal lng;
    private BigDecimal lat;
    private Long contactId;
    private String accessNote;
    private String floor;
    private Integer status;
    private LocalDateTime createdAt;
}
