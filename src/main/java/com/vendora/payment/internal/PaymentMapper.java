package com.vendora.payment.internal;

import com.vendora.payment.dto.DtoPayment;
import com.vendora.payment.domain.Payment;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public DtoPayment toDto(Payment payment) {
        DtoPayment dto = new DtoPayment();
        BeanUtils.copyProperties(payment, dto);
        dto.setOrderId(payment.getOrder().getId());
        return dto;
    }
}
