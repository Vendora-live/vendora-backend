package com.vendora.dto.request;

import lombok.Data;

@Data
public class DtoRefundRequest {
    private Long orderItemId;
    private String reason;
}
