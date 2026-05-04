package com.rms.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("contract_template")
public class ContractTemplate {
    @TableId(type = IdType.AUTO) private Long id;
    private String name;
    private String contractType;
    private String description;
    private String paymentTermsDefault;
    private String serviceScope;
    private Integer isBuiltin;
    private Integer status;
    private LocalDateTime createdAt;
}
