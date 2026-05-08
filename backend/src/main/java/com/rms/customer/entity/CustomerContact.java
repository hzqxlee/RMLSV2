package com.rms.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("customer_contact")
public class CustomerContact {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;
    private String name;
    private String position;
    private String phone;
    private String phone2;
    private String email;
    private String wxOpenid;
    private Integer isPrimary;
    private Integer canApprove;
    private Integer status;
    private LocalDateTime createdAt;
}
