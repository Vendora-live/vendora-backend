package com.vendora.payment.dto;

import com.vendora.payment.domain.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DtoPaymentRequest {

    @NotNull
    private Long orderId;

    private String stripeToken;

    private PaymentMethod paymentMethod = PaymentMethod.CREDIT_CARD; // Default
}
