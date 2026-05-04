package com.rms.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("purchase_request_item")
public class PurchaseRequestItem {
    @TableId(type = IdType.AUTO) private Long id;
    private Long requestId;
    private Integer sortNo;
    private String name;
    private String spec;
    private BigDecimal qty;
    private String unit;
    private BigDecimal estUnitPrice;
    private BigDecimal actualUnitPrice;
    private String sourcePlatform;
    private String sourceUrl;
    private String sourceTitle;
    private BigDecimal sourcePrice;
    private String sellerName;
    private String sellerRating;
    private String photoUrls;
    private String remark;
    private Long partsId;
    private BigDecimal receivedQty;
}
