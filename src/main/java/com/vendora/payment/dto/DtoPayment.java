package com.vendora.payment.dto;

import com.vendora.shared.BaseDto;
import com.vendora.payment.domain.PaymentMethod;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.domain.PaymentStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoPayment extends BaseDto {

    private Long orderId;
    private BigDecimal amount;
    private PaymentMethod method;
    private PaymentStatus status;
    private String transactionKey;
    private String errorMessage;
    private PaymentProvider provider;
    /** The page to pay on; only right after creating the payment. */
    private String redirectUrl;
}
