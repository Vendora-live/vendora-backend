package com.vendora.refund.dto;

import com.vendora.shared.BaseDto;
import com.vendora.refund.domain.RefundRequestStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoRefundResponse extends BaseDto {

    private Long orderItemId;
    private String productName;
    private Long subOrderId;
    private Long masterOrderId;
    private String storeName;
    private String customerName;
    private String reason;
    private RefundRequestStatus status;
    private String rejectionReason;
    private BigDecimal refundAmount;
}
