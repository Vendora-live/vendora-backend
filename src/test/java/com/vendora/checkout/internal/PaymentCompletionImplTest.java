package com.vendora.checkout.internal;

import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.order.domain.OrderTestStates;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.PaymentRecords;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentCompletionImplTest {

    private static final Long ORDER_ID = 100L;
    private static final PaidInfo PAID = new PaidInfo("cs_1", "pi_1");

    @Mock IOrderService orderService;
    @Mock PaymentRecords paymentRecords;

    private PaymentCompletionImpl completion;
    private Order master;

    @BeforeEach
    void setUp() {
        completion = new PaymentCompletionImpl(orderService, paymentRecords);
        master = new Order();
        master.setId(ORDER_ID);
    }

    @Test
    void a_pending_order_gets_its_payment_marked_succeeded_then_is_marked_paid() {
        OrderTestStates.withStatus(master, OrderStatus.PENDING);
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);

        completion.completePayment(ORDER_ID, PAID);

        InOrder order = inOrder(orderService, paymentRecords);
        order.verify(orderService).lockMasterOrder(ORDER_ID);
        order.verify(paymentRecords).markSucceeded(ORDER_ID, "cs_1", "pi_1");
        order.verify(orderService).markPaid(master);
    }

    @Test
    void a_repeat_call_for_an_already_paid_order_does_nothing() {
        OrderTestStates.withStatus(master, OrderStatus.PAID);
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);

        completion.completePayment(ORDER_ID, PAID);

        verify(paymentRecords, never()).markSucceeded(any(), any(), any());
        verify(orderService, never()).markPaid(any());
    }

    @Test
    void a_payment_for_a_cancelled_order_is_logged_and_not_applied_and_does_not_throw() {
        OrderTestStates.withStatus(master, OrderStatus.CANCELLED);
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);

        completion.completePayment(ORDER_ID, PAID);

        verify(paymentRecords, never()).markSucceeded(any(), any(), any());
        verify(orderService, never()).markPaid(any());
    }
}
