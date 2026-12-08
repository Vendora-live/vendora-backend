package com.vendora.services;

import com.stripe.exception.ApiConnectionException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.checkout.Session;
import com.vendora.entities.Order;
import com.vendora.entities.Payment;
import com.vendora.enums.PaymentStatus;
import com.vendora.repositories.PaymentRepository;
import com.vendora.services.impl.PaymentReconciler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** A lost webhook must never leave "Stripe charged the card" but "order PENDING". */
@ExtendWith(MockitoExtension.class)
class PaymentReconcilerTest {

    private static final Long ORDER_ID = 831L;

    @Mock PaymentRepository paymentRepository;
    @Mock IPaymentService paymentService;

    private PaymentReconciler reconciler;

    @BeforeEach
    void setUp() {
        reconciler = new PaymentReconciler(paymentRepository, paymentService,
                mock(org.springframework.transaction.PlatformTransactionManager.class));
    }

    private Payment pending(String key) {
        Order order = new Order();
        order.setId(ORDER_ID);
        Payment p = new Payment();
        p.setOrder(order);
        p.setStatus(PaymentStatus.PENDING);
        p.setTransactionKey(key);
        return p;
    }

    private PaymentIntent intent(String status) {
        PaymentIntent pi = mock(PaymentIntent.class);
        when(pi.getStatus()).thenReturn(status);
        lenient().when(pi.getId()).thenReturn("pi_x");
        return pi;
    }

    @Test
    void succeeded_intent_marks_the_order_paid() throws Exception {
        PaymentIntent succeeded = intent("succeeded");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_x")).thenReturn(succeeded);

            assertTrue(reconciler.reconcile(pending("pi_x")));

            verify(paymentService).updatePaymentStatus(ORDER_ID, PaymentStatus.SUCCESS, null, "pi_x");
        }
    }

    @Test
    void unpaid_or_processing_intent_changes_nothing() throws Exception {
        PaymentIntent unpaid = intent("requires_payment_method");
        PaymentIntent processing = intent("processing");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_x")).thenReturn(unpaid);
            assertFalse(reconciler.reconcile(pending("pi_x")));

            stripe.when(() -> PaymentIntent.retrieve("pi_x")).thenReturn(processing);
            assertFalse(reconciler.reconcile(pending("pi_x")));

            verifyNoInteractions(paymentService);
        }
    }

    @Test
    void paid_checkout_session_marks_the_order_paid_with_its_intent() throws Exception {
        Session session = mock(Session.class);
        when(session.getPaymentStatus()).thenReturn("paid");
        when(session.getPaymentIntent()).thenReturn("pi_from_session");
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            stripe.when(() -> Session.retrieve("cs_x")).thenReturn(session);

            assertTrue(reconciler.reconcile(pending("cs_x")));

            verify(paymentService).updatePaymentStatus(ORDER_ID, PaymentStatus.SUCCESS, null, "pi_from_session");
        }
    }

    @Test
    void unpaid_checkout_session_changes_nothing() throws Exception {
        Session session = mock(Session.class);
        when(session.getPaymentStatus()).thenReturn("unpaid");
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            stripe.when(() -> Session.retrieve("cs_x")).thenReturn(session);

            assertFalse(reconciler.reconcile(pending("cs_x")));
            verifyNoInteractions(paymentService);
        }
    }

    @Test
    void non_pending_payment_is_not_looked_up() throws Exception {
        Payment done = pending("pi_x");
        done.setStatus(PaymentStatus.SUCCESS);
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            assertFalse(reconciler.reconcile(done));
            stripe.verifyNoInteractions();
        }
    }

    // ── closeIfUnpaid: before an unpaid order is cancelled, nothing may still be chargeable ──

    @Test
    void close_cancels_an_open_intent_so_it_can_no_longer_be_paid() throws Exception {
        PaymentIntent open = intent("requires_payment_method");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_x")).thenReturn(open);

            assertTrue(reconciler.closeIfUnpaid(pending("pi_x")));

            verify(open).cancel();
            verifyNoInteractions(paymentService);
        }
    }

    @Test
    void close_marks_a_charged_intent_paid_instead_of_cancelling() throws Exception {
        PaymentIntent succeeded = intent("succeeded");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_x")).thenReturn(succeeded);

            assertFalse(reconciler.closeIfUnpaid(pending("pi_x")));

            verify(paymentService).updatePaymentStatus(ORDER_ID, PaymentStatus.SUCCESS, null, "pi_x");
            verify(succeeded, never()).cancel();
        }
    }

    @Test
    void close_leaves_a_processing_intent_alone() throws Exception {
        PaymentIntent processing = intent("processing");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_x")).thenReturn(processing);

            assertFalse(reconciler.closeIfUnpaid(pending("pi_x")));

            verify(processing, never()).cancel();
        }
    }

    @Test
    void close_expires_an_open_checkout_session() throws Exception {
        Session session = mock(Session.class);
        when(session.getPaymentStatus()).thenReturn("unpaid");
        when(session.getStatus()).thenReturn("open");
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            stripe.when(() -> Session.retrieve("cs_x")).thenReturn(session);

            assertTrue(reconciler.closeIfUnpaid(pending("cs_x")));

            verify(session).expire();
        }
    }

    @Test
    void close_without_a_stripe_object_is_safe() throws Exception {
        assertTrue(reconciler.closeIfUnpaid(pending(null)));
    }

    @Test
    void sweep_checks_stale_pending_payments_and_one_failure_does_not_stop_the_rest() {
        Payment broken = pending("pi_broken");
        Payment paid = pending("pi_x");
        when(paymentRepository.findByStatusAndUpdatedAtBetween(eq(PaymentStatus.PENDING), any(), any()))
                .thenReturn(List.of(broken, paid));
        PaymentIntent succeeded = intent("succeeded");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_broken"))
                    .thenThrow(new ApiConnectionException("stripe down"));
            stripe.when(() -> PaymentIntent.retrieve("pi_x")).thenReturn(succeeded);

            reconciler.sweep();

            verify(paymentService).updatePaymentStatus(ORDER_ID, PaymentStatus.SUCCESS, null, "pi_x");
        }
    }
}
