package com.rms.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("purchase_request")
public class PurchaseRequest {
    @TableId(type = IdType.AUTO) private Long id;
    private String requestNo;
    private Long applicantId;
    private String applicantName;
    private Long taskId;
    private String reqType;
    private String priority;
    private String reason;
    private BigDecimal totalEstimated;
    private BigDecimal totalActual;
    private String status;
    private String reviewComment;
    private String approveComment;
    private String rejectReason;
    private Long reviewedBy;
    private LocalDateTime reviewedAt;
    private Long approvedBy;
    private LocalDateTime approvedAt;
    private Long purchasedBy;
    private LocalDateTime purchasedAt;
    private LocalDateTime arrivedAt;
    private LocalDateTime stockedAt;
    private BigDecimal paidAmount;
    private String paymentMethod;
    private String paymentNo;
    private LocalDateTime paidAt;
    private String paymentRemark;
    private String invoiceNo;
    private BigDecimal invoiceAmount;
    private String invoiceFileUrl;
    private LocalDateTime invoicedAt;
    private String arrivedRemark;
    private String stockRemark;
    private String courierCompany;
    private String trackingNo;
    /** 收件人手机（后 4 位即可），用于快递100 查件校验。 */
    private String receiverPhone;
    private LocalDateTime shippedAt;
    private String remark;
    private LocalDateTime createdAt;
}
