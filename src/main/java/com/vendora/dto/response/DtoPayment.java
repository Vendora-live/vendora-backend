package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import com.vendora.enums.PaymentMethod;
import com.vendora.enums.PaymentStatus;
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
}
