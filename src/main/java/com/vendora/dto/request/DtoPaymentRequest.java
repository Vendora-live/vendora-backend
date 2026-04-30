package com.vendora.dto.request;

import com.vendora.enums.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DtoPaymentRequest {

    @NotNull
    private Long orderId;

    private String stripeToken;

    private PaymentMethod paymentMethod = PaymentMethod.CREDIT_CARD; // Default
}
