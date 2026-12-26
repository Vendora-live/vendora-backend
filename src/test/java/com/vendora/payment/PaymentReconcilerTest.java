package com.vendora.payment;

import com.vendora.order.domain.Order;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.internal.CloseResult;
import com.vendora.payment.internal.PaymentGateway;
import com.vendora.payment.internal.PaymentGateways;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.payment.internal.ProviderPayment;
import com.vendora.payment.internal.ProviderPayment.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** A lost webhook must never leave "the card was charged" but "order PENDING". */
@ExtendWith(MockitoExtension.class)
class PaymentReconcilerTest {

    private static final Long ORDER_ID = 831L;
    private static final PaidInfo PAID = new PaidInfo(PaymentProvider.STRIPE, "ref", "pi_x", BigDecimal.TEN, "TRY");

    @Mock PaymentRepository paymentRepository;
    @Mock PaymentCompletion paymentCompletion;
    @Mock PaymentGateways gateways;
    @Mock PaymentGateway gateway;

    private PaymentReconciler reconciler;

    @BeforeEach
    void setUp() {
        lenient().when(gateways.get(PaymentProvider.STRIPE)).thenReturn(gateway);
        reconciler = new PaymentReconciler(paymentRepository, mock(com.vendora.payment.internal.PaymentPageRepository.class), paymentCompletion, gateways, mock(PlatformTransactionManager.class));
    }

    private Payment pending(String ref) {
        Order order = new Order();
        order.setId(ORDER_ID);
        Payment p = new Payment();
        p.setOrder(order);
        p.setStatus(PaymentStatus.PENDING);
        p.setTransactionKey(ref);
        return p;
    }

    private static ProviderPayment found(Status status) {
        return new ProviderPayment(status, "ref", "pi_x", BigDecimal.TEN, "TRY", null);
    }

    @Test
    void a_paid_payment_completes_the_order() {
        when(gateway.fetch("ref")).thenReturn(found(Status.PAID));

        assertEquals(Status.PAID, reconciler.check(pending("ref")).status());

        verify(paymentCompletion).completePayment(ORDER_ID, PAID);
    }

    @Test
    void anything_else_changes_nothing() {
        for (Status status : List.of(Status.OPEN, Status.PROCESSING, Status.CLOSED)) {
            when(gateway.fetch("ref")).thenReturn(found(status));
            reconciler.check(pending("ref"));
        }
        verifyNoInteractions(paymentCompletion);
    }

    // ── closeIfUnpaid: before an unpaid order is cancelled, nothing may still be chargeable ──

    @Test
    void close_closes_an_open_payment() {
        when(gateway.fetch("ref")).thenReturn(found(Status.OPEN));
        when(gateway.close("ref")).thenReturn(CloseResult.CLOSED);

        assertTrue(reconciler.closeIfUnpaid(pending("ref")));

        verify(gateway).close("ref");
    }

    @Test
    void close_completes_a_charged_payment_instead() {
        when(gateway.fetch("ref")).thenReturn(found(Status.PAID));

        assertFalse(reconciler.closeIfUnpaid(pending("ref")));

        verify(paymentCompletion).completePayment(ORDER_ID, PAID);
        verify(gateway, never()).close(any());
    }

    @Test
    void close_completes_a_payment_made_in_the_last_moment() {
        when(gateway.fetch("ref")).thenReturn(found(Status.OPEN), found(Status.PAID));
        when(gateway.close("ref")).thenReturn(CloseResult.ALREADY_PAID);

        assertFalse(reconciler.closeIfUnpaid(pending("ref")));

        verify(paymentCompletion).completePayment(ORDER_ID, PAID);
    }

    @Test
    void close_leaves_a_processing_payment_alone_and_accepts_a_closed_one() {
        when(gateway.fetch("ref")).thenReturn(found(Status.PROCESSING), found(Status.CLOSED));

        assertFalse(reconciler.closeIfUnpaid(pending("ref")));
        assertTrue(reconciler.closeIfUnpaid(pending("ref")));

        verify(gateway, never()).close(any());
    }

    @Test
    void sweep_goes_on_after_a_failure() {
        when(paymentRepository.findByStatusAndUpdatedAtBetween(eq(PaymentStatus.PENDING), any(), any()))
                .thenReturn(List.of(pending("broken"), pending("ref")));
        when(gateway.fetch("broken")).thenThrow(PaymentProviderException.unavailable(PaymentProvider.STRIPE, null));
        when(gateway.fetch("ref")).thenReturn(found(Status.PAID));

        reconciler.sweep();

        verify(paymentCompletion).completePayment(ORDER_ID, PAID);
    }
}
