package com.vendora.payment;

import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * What refund and checkout need from the payment records. Not part of IPaymentService:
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

    /** PENDING payment of the order -> SUCCESS; a null key keeps the stored one. Call inside a transaction. */
    public void markSucceeded(Long orderId, String transactionKey, String paymentIntentId) {
        Payment payment = paymentRepository.findByOrderIdAndStatus(orderId, PaymentStatus.PENDING)
                .orElseThrow(() -> new BaseException(
                        new ErrorMessage(MessageType.NO_PAYMENT_FOUND_FOR_THIS_ORDER, orderId.toString())));
        payment.setStatus(PaymentStatus.SUCCESS);
        if (transactionKey != null) {
            payment.setTransactionKey(transactionKey);
        }
        if (paymentIntentId != null) {
            payment.setPaymentIntentId(paymentIntentId);
        }
        paymentRepository.save(payment);
    }

    /** The order was cancelled unpaid: its payment, if any, is FAILED. Call inside a transaction. */
    public void markFailed(Long orderId) {
        paymentRepository.findByOrderId(orderId).ifPresent(payment -> {
            payment.setStatus(PaymentStatus.FAILED);
            paymentRepository.save(payment);
        });
    }
}
