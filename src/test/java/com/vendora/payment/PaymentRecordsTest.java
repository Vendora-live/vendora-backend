package com.vendora.payment;

import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentRecordsTest {

    private static final Long ORDER_ID = 7L;

    @Mock PaymentRepository paymentRepository;
    @Mock jakarta.persistence.EntityManager entityManager;
    @InjectMocks PaymentRecords paymentRecords;

    private static PaidInfo paid(String key, String charge) {
        return new PaidInfo(com.vendora.payment.domain.PaymentProvider.STRIPE, key, charge, java.math.BigDecimal.TEN, "TRY");
    }

    private Payment payment(PaymentStatus status) {
        Payment p = new Payment();
        p.setStatus(status);
        p.setTransactionKey("pi_old");
        return p;
    }

    @Test
    void markSucceeded_turns_the_pending_payment_into_SUCCESS_and_sets_the_keys() {
        Payment p = payment(PaymentStatus.PENDING);
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(p));

        paymentRecords.markSucceeded(ORDER_ID, paid("cs_1", "pi_1"));

        assertEquals(PaymentStatus.SUCCESS, p.getStatus());
        assertEquals("cs_1", p.getTransactionKey());
        assertEquals("pi_1", p.getPaymentIntentId());
        verify(paymentRepository).save(p);
    }

    @Test
    void markSucceeded_keeps_a_key_that_is_not_given() {
        Payment p = payment(PaymentStatus.PENDING);
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(p));

        paymentRecords.markSucceeded(ORDER_ID, paid(null, "pi_1"));

        assertEquals("pi_old", p.getTransactionKey());
        assertEquals("pi_1", p.getPaymentIntentId());
    }

    /** The first page expired (FAILED), the second one was paid: the money counts. */
    @Test
    void markSucceeded_accepts_a_payment_whose_earlier_attempt_expired() {
        Payment p = payment(PaymentStatus.FAILED);
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(p));

        paymentRecords.markSucceeded(ORDER_ID, paid("cs_2", "pi_2"));

        assertEquals(PaymentStatus.SUCCESS, p.getStatus());
    }

    @Test
    void markSucceeded_without_a_payment_throws_NO_PAYMENT_FOUND() {
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.empty());

        BaseException ex = assertThrows(BaseException.class, () -> paymentRecords.markSucceeded(ORDER_ID, paid("cs", "pi")));

        assertEquals(MessageType.NO_PAYMENT_FOUND_FOR_THIS_ORDER, ex.getMessageType());
    }

    @Test
    void markFailed_flips_the_payment_of_the_order_to_FAILED() {
        Payment p = payment(PaymentStatus.PENDING);
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(p));

        paymentRecords.markFailed(ORDER_ID);

        assertEquals(PaymentStatus.FAILED, p.getStatus());
        verify(paymentRepository).save(p);
    }

    @Test
    void markFailed_without_a_payment_does_nothing() {
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.empty());

        paymentRecords.markFailed(ORDER_ID);

        verify(paymentRepository, never()).save(any());
    }
}
