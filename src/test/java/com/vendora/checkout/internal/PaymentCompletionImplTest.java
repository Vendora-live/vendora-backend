package com.vendora.checkout.internal;

import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.order.domain.OrderTestStates;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.UnexpectedPaymentReceived;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentCompletionImplTest {

    private static final Long ORDER_ID = 100L;
    private static final PaidInfo PAID = paid("pi_1", "40.15", "TRY");

    @Mock IOrderService orderService;
    @Mock PaymentRecords paymentRecords;
    @Mock ApplicationEventPublisher events;

    private PaymentCompletionImpl completion;
    private Order master;

    private static PaidInfo paid(String charge, String amount, String currency) {
        return new PaidInfo(PaymentProvider.STRIPE, "cs_1", charge, new BigDecimal(amount), currency);
    }

    @BeforeEach
    void setUp() {
        completion = new PaymentCompletionImpl(orderService, paymentRecords, events);
        master = new Order();
        master.setId(ORDER_ID);
        master.setGrandTotal(new BigDecimal("40.15"));
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);
    }

    private void storedCharge(String charge) {
        Payment payment = new Payment();
        payment.setPaymentIntentId(charge);
        when(paymentRecords.findCurrent(ORDER_ID)).thenReturn(Optional.of(payment));
    }

    private void assertNothingApplied() {
        verify(paymentRecords, never()).markSucceeded(any(), any());
        verify(orderService, never()).markPaid(any());
    }

    @Test
    void a_pending_order_gets_its_payment_marked_succeeded_then_is_marked_paid() {
        OrderTestStates.withStatus(master, OrderStatus.PENDING);

        completion.completePayment(ORDER_ID, PAID);

        InOrder order = inOrder(orderService, paymentRecords);
        order.verify(orderService).lockMasterOrder(ORDER_ID);
        order.verify(paymentRecords).markSucceeded(ORDER_ID, PAID);
        order.verify(orderService).markPaid(master);
        verifyNoInteractions(events);
    }

    @Test
    void wrong_amount_or_currency_is_not_accepted() {
        OrderTestStates.withStatus(master, OrderStatus.PENDING);

        completion.completePayment(ORDER_ID, paid("pi_1", "4.15", "TRY"));
        completion.completePayment(ORDER_ID, paid("pi_1", "40.15", "USD"));

        assertNothingApplied();
    }

    @Test
    void the_same_payment_twice_does_nothing() {
        OrderTestStates.withStatus(master, OrderStatus.PAID);
        storedCharge("pi_1");

        completion.completePayment(ORDER_ID, PAID);

        assertNothingApplied();
        verifyNoInteractions(events);
    }

    @Test
    void a_second_payment_or_one_for_a_cancelled_order_goes_back() {
        storedCharge("pi_first");
        OrderTestStates.withStatus(master, OrderStatus.PAID);
        completion.completePayment(ORDER_ID, PAID);

        storedCharge(null);
        OrderTestStates.withStatus(master, OrderStatus.CANCELLED);
        completion.completePayment(ORDER_ID, PAID);

        assertNothingApplied();
        ArgumentCaptor<UnexpectedPaymentReceived> sent = ArgumentCaptor.forClass(UnexpectedPaymentReceived.class);
        verify(events, times(2)).publishEvent(sent.capture());
        assertEquals("pi_1", sent.getValue().chargeRef());
        assertEquals(new BigDecimal("40.15"), sent.getValue().amount());
    }

    /** We cannot tell a repeat from a second payment here, so no money moves by itself. */
    @Test
    void a_paid_order_without_a_stored_charge_is_never_refunded_automatically() {
        OrderTestStates.withStatus(master, OrderStatus.PAID);
        storedCharge(null);

        completion.completePayment(ORDER_ID, PAID);

        assertNothingApplied();
        verifyNoInteractions(events);
    }
}
