package com.vendora.payment.dto;

import com.vendora.payment.domain.PaymentMethod;
import com.vendora.payment.domain.PaymentProvider;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DtoPaymentRequest {

    @NotNull
    private Long orderId;

    private String stripeToken;

    /** Null = STRIPE (older apps do not send it). */
    private PaymentProvider provider;

    private PaymentMethod paymentMethod = PaymentMethod.CREDIT_CARD; // Default
}
