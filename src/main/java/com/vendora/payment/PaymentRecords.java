package com.vendora.payment;

import com.vendora.payment.domain.Payment;
import com.vendora.payment.internal.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * What order, refund and checkout need from the payment records. Not part of IPaymentService:
 * PaymentServiceImpl depends on IOrderService, so going through it would be a bean cycle.
 */
@Component
@RequiredArgsConstructor
public class PaymentRecords {

    private final PaymentRepository paymentRepository;

    public Optional<Payment> findByOrderId(Long orderId) {
        return paymentRepository.findByOrderId(orderId);
    }

    public Payment save(Payment payment) {
        return paymentRepository.save(payment);
    }
}
