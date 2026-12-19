package com.vendora.integration;

import com.stripe.model.PaymentIntent;
import com.vendora.account.domain.Address;
import com.vendora.order.domain.Order;
import com.vendora.payment.domain.Payment;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.checkout.CheckoutFacade;
import com.vendora.payment.IPaymentService;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Lost webhook: Stripe charged the card, our payment is still PENDING. Tapping "Pay" again
 * answers PAYMENT_ALREADY_COMPLETED and the order must be PAID afterwards: the mark-paid
 * runs in its own transaction, so the thrown exception does not roll it back.
 */
class PaymentReconcileIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private IPaymentService paymentService;

    @Test
    void pay_again_after_lost_webhook_marks_order_paid_and_reports_already_completed() {
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);
        Order order = createOrder(buyer, address, null, OrderStatus.PENDING);
        String intentId = "pi_lost_" + uid();
        createPendingPayment(order, intentId);

        PaymentIntent charged = mock(PaymentIntent.class);
        when(charged.getId()).thenReturn(intentId);
        when(charged.getStatus()).thenReturn("succeeded");

        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve(intentId)).thenReturn(charged);

            BaseException ex = assertThrows(BaseException.class,
                    () -> paymentService.createPaymentIntent(order.getId(), buyer.getId()));
            assertTrue(ex.getMessage().startsWith(MessageType.PAYMENT_ALREADY_COMPLETED.getMessage()));
        }

        Payment payment = paymentRepository.findByOrderId(order.getId()).orElseThrow();
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
        assertEquals(intentId, payment.getPaymentIntentId());
        assertEquals(OrderStatus.PAID, orderRepository.findById(order.getId()).orElseThrow().getStatus());
    }

    @Autowired
    private CheckoutFacade checkoutFacade;

    @Test
    void cancel_after_lost_webhook_is_refused_and_the_order_ends_up_paid() {
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        Order order = createOrder(buyer, createAddress(buyer), null, OrderStatus.PENDING);
        String intentId = "pi_lost_" + uid();
        createPendingPayment(order, intentId);

        PaymentIntent charged = mock(PaymentIntent.class);
        when(charged.getId()).thenReturn(intentId);
        when(charged.getStatus()).thenReturn("succeeded");

        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve(intentId)).thenReturn(charged);

            BaseException ex = assertThrows(BaseException.class,
                    () -> checkoutFacade.cancelByBuyer(order.getId(), buyer.getId()));
            assertTrue(ex.getMessage().startsWith(MessageType.ORDER_CANNOT_BE_CANCELLED.getMessage()));
        }

        assertEquals(OrderStatus.PAID, orderRepository.findById(order.getId()).orElseThrow().getStatus());
        assertEquals(PaymentStatus.SUCCESS, paymentRepository.findByOrderId(order.getId()).orElseThrow().getStatus());
    }
}
