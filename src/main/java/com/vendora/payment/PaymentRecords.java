package com.vendora.payment;

import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import jakarta.persistence.EntityManager;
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
    private final EntityManager entityManager;

    public Optional<Payment> findByOrderId(Long orderId) {
        return paymentRepository.findByOrderId(orderId);
    }

    /**
     * Call with the master order locked. Re-reads the row: an entity loaded earlier in the same request
     * (Open-Session-in-View) can be older than the lock.
     */
    public Optional<Payment> findCurrent(Long lockedOrderId) {
        Optional<Payment> payment = paymentRepository.findByOrderId(lockedOrderId);
        payment.ifPresent(entityManager::refresh);
        return payment;
    }

    public Payment save(Payment payment) {
        return paymentRepository.save(payment);
    }

    /**
     * The payment of the order -> SUCCESS; a null key keeps the stored one. FAILED is fine too: an older attempt
     * may have expired before the one that was paid. Call with the order locked.
     */
    public void markSucceeded(Long orderId, PaidInfo paid) {
        Payment payment = findCurrent(orderId).orElseThrow(() -> new BaseException(
                new ErrorMessage(MessageType.NO_PAYMENT_FOUND_FOR_THIS_ORDER, orderId.toString())));
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setProvider(paid.provider());
        if (paid.transactionKey() != null) {
            payment.setTransactionKey(paid.transactionKey());
        }
        if (paid.paymentIntentId() != null) {
            payment.setPaymentIntentId(paid.paymentIntentId());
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
