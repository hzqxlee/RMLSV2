package com.rms.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("contract_instrument")
public class ContractInstrument {
    @TableId(type = IdType.AUTO) private Long id;
    private Long contractId;
    private Long instrumentId;
    private String instrumentName;
    private String brand;
    private String model;
    private String serialNo;
    private Integer inspectionFreq;
    private String inspectionReq;
    @TableField("inspection_2_freq") private Integer inspection2Freq;
    @TableField("inspection_2_req") private String inspection2Req;
    private Integer pmFreq;
    private String pmReq;
    private String partsPolicy;
    private BigDecimal partsLimitAmount;
    private String remark;
}
