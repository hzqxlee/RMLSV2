package com.rms.external;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("enterprise_cache")
public class EnterpriseCache {
    @TableId(type = IdType.AUTO) private Long id;
    private String keyword;
    private String name;
    private String creditCode;
    private String legalPerson;
    private String regStatus;
    private String regLocation;
    private String regCapital;
    private String estiblishTime;
    private String city;
    private String district;
    private String districtCode;
    private String businessScope;
    private String industry;
    private String source;
    private Integer hitCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
