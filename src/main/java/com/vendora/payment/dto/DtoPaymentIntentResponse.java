package com.vendora.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DtoPaymentIntentResponse {
    private String clientSecret;
    private String paymentIntentId;
}
