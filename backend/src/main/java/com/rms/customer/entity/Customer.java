package com.rms.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("customer")
public class Customer {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;
    private String shortName;
    private String creditCode;
    private String customerLevel;
    private String industry;
    private String region;
    private String regionName;
    private String address;
    private String invoiceTitle;
    private String invoiceTaxNo;
    private String invoiceBank;
    private String invoiceAccount;
    private String invoicePhone;
    private String invoiceAddress;
    private String remark;

    private Integer status;

    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
