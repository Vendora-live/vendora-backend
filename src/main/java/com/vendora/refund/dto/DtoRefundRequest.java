package com.vendora.refund.dto;

import lombok.Data;

@Data
public class DtoRefundRequest {
    private Long orderItemId;
    private String reason;
}
