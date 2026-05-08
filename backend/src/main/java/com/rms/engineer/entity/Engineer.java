package com.rms.engineer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("engineer")
public class Engineer {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String realName;
    private String phone;
    private String employeeNo;
    private Integer isOutsourced;
    private String outsourceCompany;
    private String region;
    private String skills;
    private String level;
    private String status;
    private BigDecimal hourlyRate;
    private String avatarColor;
    private BigDecimal currentLng;
    private BigDecimal currentLat;
    private LocalDateTime lastLocationTime;
    private LocalDateTime createdAt;
}
