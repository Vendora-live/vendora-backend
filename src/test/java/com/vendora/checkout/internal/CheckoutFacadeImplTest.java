package com.vendora.checkout.internal;

import com.stripe.exception.ApiConnectionException;
import com.vendora.account.domain.User;
import com.vendora.notification.IEmailService;
import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.order.domain.OrderTestStates;
import com.vendora.order.dto.DtoOrder;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.PaymentCompletion;
import com.vendora.payment.PaymentReconciler;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckoutFacadeImplTest {

    private static final Long ORDER_ID = 100L;
    private static final Long USER_ID = 1L;

    @Mock IOrderService orderService;
    @Mock PaymentRecords paymentRecords;
    @Mock PaymentReconciler paymentReconciler;
    @Mock IEmailService emailService;
    @Mock PaymentCompletion paymentCompletion;
    @Mock PlatformTransactionManager txManager;

    private CheckoutFacadeImpl facade;
    private Order master;

    @BeforeEach
    void setUp() {
        facade = new CheckoutFacadeImpl(orderService, paymentRecords, paymentReconciler, emailService,
                paymentCompletion, txManager);
        User buyer = new User();
        buyer.setId(USER_ID);
        buyer.setEmail("buyer@test.com");
        buyer.setPreferredLanguage("en");
        master = new Order();
        master.setId(ORDER_ID);
        master.setUser(buyer);
        OrderTestStates.withStatus(master, OrderStatus.PENDING);
    }

    private Payment pendingPayment() {
        Payment payment = new Payment();
        payment.setId(9L);
        payment.setStatus(PaymentStatus.PENDING);
        return payment;
    }

    // ── placeOrder / completePayment ─────────────────────────────────────────

    @Test
    void placeOrder_delegates_to_the_order_module() {
        DtoOrderRequest request = new DtoOrderRequest();
        DtoOrder created = new DtoOrder();
        when(orderService.createOrder(USER_ID, request)).thenReturn(created);

        assertSame(created, facade.placeOrder(USER_ID, request));
    }

    @Test
    void completePayment_delegates_to_the_payment_completion() {
        PaidInfo paid = new PaidInfo("cs_1", "pi_1");

        facade.completePayment(ORDER_ID, paid);

        verify(paymentCompletion).completePayment(ORDER_ID, paid);
    }

    // ── cancelByBuyer ────────────────────────────────────────────────────────

    @Test
    void cancelByBuyer_cancels_a_pending_order_without_payment_and_mails_the_buyer() {
        when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(master);
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.empty());
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);

        facade.cancelByBuyer(ORDER_ID, USER_ID);

        InOrder order = inOrder(orderService, paymentRecords);
        order.verify(orderService).cancelUnpaid(master);
        order.verify(paymentRecords).markFailed(ORDER_ID);
        verify(emailService).sendOrderCancellationEmail("buyer@test.com", "100", "Your own choice", "en");
    }

    @Test
    void cancelByBuyer_closes_the_open_payment_before_cancelling() throws Exception {
        Payment payment = pendingPayment();
        when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(master);
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment)).thenReturn(true);
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);

        facade.cancelByBuyer(ORDER_ID, USER_ID);

        InOrder order = inOrder(paymentReconciler, orderService, paymentRecords);
        order.verify(paymentReconciler).closeIfUnpaid(payment);
        order.verify(orderService).lockMasterOrder(ORDER_ID);
        order.verify(orderService).cancelUnpaid(master);
        order.verify(paymentRecords).markFailed(ORDER_ID);
    }

    @Test
    void cancelByBuyer_rejects_an_order_of_someone_else() {
        when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(master);

        BaseException ex = assertThrows(BaseException.class, () -> facade.cancelByBuyer(ORDER_ID, 999L));

        assertEquals(MessageType.UNAUTHORIZED, ex.getMessageType());
        verify(orderService, never()).cancelUnpaid(any());
        verifyNoInteractions(paymentReconciler, emailService);
    }

    @Test
    void cancelByBuyer_treats_a_sub_order_id_as_not_found_before_any_provider_call() {
        Order sub = new Order();
        sub.setId(7L);
        sub.setUser(master.getUser());
        sub.setParentOrder(master);
        OrderTestStates.withStatus(sub, OrderStatus.PENDING);
        when(orderService.findEntityOrderById(7L)).thenReturn(sub);

        BaseException ex = assertThrows(BaseException.class, () -> facade.cancelByBuyer(7L, USER_ID));

        assertEquals(MessageType.ORDER_NOT_FOUND, ex.getMessageType());
        verify(orderService, never()).lockMasterOrder(any());
        verify(orderService, never()).cancelUnpaid(any());
        verifyNoInteractions(paymentReconciler, paymentRecords, emailService);
    }

    @Test
    void cancelByBuyer_rejects_an_order_that_is_not_pending() {
        OrderTestStates.withStatus(master, OrderStatus.PAID);
        when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(master);

        BaseException ex = assertThrows(BaseException.class, () -> facade.cancelByBuyer(ORDER_ID, USER_ID));

        assertEquals(MessageType.ORDER_CANNOT_BE_CANCELLED, ex.getMessageType());
        verify(orderService, never()).cancelUnpaid(any());
    }

    // Lost webhook: Stripe has the money but the order still looks PENDING here.
    @Test
    void cancelByBuyer_refuses_when_stripe_already_charged_the_card() throws Exception {
        Payment payment = pendingPayment();
        when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(master);
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment)).thenReturn(false);

        BaseException ex = assertThrows(BaseException.class, () -> facade.cancelByBuyer(ORDER_ID, USER_ID));

        assertEquals(MessageType.ORDER_CANNOT_BE_CANCELLED, ex.getMessageType());
        assertTrue(ex.getMessage().contains("payment already received"));
        verify(orderService, never()).cancelUnpaid(any());
        verify(paymentRecords, never()).markFailed(any());
        verifyNoInteractions(emailService);
    }

    @Test
    void cancelByBuyer_refuses_when_stripe_cannot_be_reached() throws Exception {
        Payment payment = pendingPayment();
        when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(master);
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment)).thenThrow(new ApiConnectionException("stripe down"));

        BaseException ex = assertThrows(BaseException.class, () -> facade.cancelByBuyer(ORDER_ID, USER_ID));

        assertEquals(MessageType.ORDER_CANNOT_BE_CANCELLED, ex.getMessageType());
        assertTrue(ex.getMessage().contains("payment check failed, try again"));
        verify(orderService, never()).cancelUnpaid(any());
    }

    @Test
    void cancelByBuyer_refuses_when_the_locked_order_was_paid_in_the_meantime() {
        when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(master);
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.empty());
        Order locked = new Order();
        locked.setId(ORDER_ID);
        locked.setUser(master.getUser());
        OrderTestStates.withStatus(locked, OrderStatus.PAID);
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(locked);

        BaseException ex = assertThrows(BaseException.class, () -> facade.cancelByBuyer(ORDER_ID, USER_ID));

        assertEquals(MessageType.ORDER_CANNOT_BE_CANCELLED, ex.getMessageType());
        verify(orderService, never()).cancelUnpaid(any());
        verifyNoInteractions(emailService);
    }

    // ── expireIfUnpaid ───────────────────────────────────────────────────────

    @Test
    void expireIfUnpaid_cancels_an_unpaid_order_and_its_payment_without_a_mail() throws Exception {
        Payment payment = pendingPayment();
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment)).thenReturn(true);
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);

        assertTrue(facade.expireIfUnpaid(ORDER_ID));

        verify(orderService).cancelUnpaid(master);
        verify(paymentRecords).markFailed(ORDER_ID);
        verifyNoInteractions(emailService);
    }

    @Test
    void expireIfUnpaid_leaves_the_order_when_stripe_has_the_money() throws Exception {
        Payment payment = pendingPayment();
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment)).thenReturn(false);

        assertFalse(facade.expireIfUnpaid(ORDER_ID));

        verify(orderService, never()).lockMasterOrder(any());
        verify(orderService, never()).cancelUnpaid(any());
    }

    @Test
    void expireIfUnpaid_returns_false_when_the_locked_order_is_no_longer_pending() {
        OrderTestStates.withStatus(master, OrderStatus.PAID);
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.empty());
        when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(master);

        assertFalse(facade.expireIfUnpaid(ORDER_ID));

        verify(orderService, never()).cancelUnpaid(any());
        verify(paymentRecords, never()).markFailed(any());
    }

    @Test
    void expireIfUnpaid_returns_false_when_stripe_cannot_be_reached() throws Exception {
        Payment payment = pendingPayment();
        when(paymentRecords.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment)).thenThrow(new ApiConnectionException("stripe down"));

        assertFalse(facade.expireIfUnpaid(ORDER_ID));

        verify(orderService, never()).cancelUnpaid(any());
    }
}
