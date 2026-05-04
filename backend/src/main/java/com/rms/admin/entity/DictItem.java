package com.rms.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("dict_item")
public class DictItem {
    @TableId(type = IdType.AUTO) private Long id;
    private String typeCode;
    @com.baomidou.mybatisplus.annotation.TableField("item_value")
    private String itemValue;
    private String label;
    private Integer sortNo;
    private Integer isDefault;
    private Integer status;
}
