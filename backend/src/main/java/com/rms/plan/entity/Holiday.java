package com.rms.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

@Data
@TableName("holiday")
public class Holiday {
    @TableId(type = IdType.AUTO)
    private Long id;
    private LocalDate holidayDate;
    private String name;
    private Integer holidayYear;
    private Integer isActive;
}
