package com.vendora.mapper;

import com.vendora.dto.response.DtoPayment;
import com.vendora.entities.Payment;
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
