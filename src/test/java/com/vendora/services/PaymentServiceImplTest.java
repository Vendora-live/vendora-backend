package com.vendora.services;

import com.vendora.dto.request.DtoPaymentRequest;
import com.stripe.model.PaymentIntent;
import com.stripe.param.PaymentIntentCreateParams;
import com.vendora.dto.response.DtoPaymentIntentResponse;
import com.vendora.entities.Order;
import com.vendora.entities.Payment;
import com.vendora.enums.PaymentStatus;
import com.vendora.entities.User;
import com.vendora.enums.OrderStatus;
import com.vendora.exception.BaseException;
import com.vendora.exception.MessageType;
import com.vendora.mapper.PaymentMapper;
import com.vendora.repositories.OrderRepository;
import com.vendora.repositories.PaymentRepository;
import com.vendora.services.impl.PaymentServiceImpl;
import com.vendora.utils.RestPageableRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    private static final Long OWNER_ID = 1L;
    private static final Long OTHER_ID = 2L;
    private static final Long ORDER_ID = 100L;

    @Mock PaymentRepository paymentRepository;
    @Mock OrderRepository orderRepository;
    @Mock IOrderService orderService;
    @Mock IEmailService emailService;
    @Mock PaymentMapper paymentMapper;

    @InjectMocks PaymentServiceImpl paymentService;

    private Order order;

    @BeforeEach
    void setUp() {
        User owner = new User();
        owner.setId(OWNER_ID);
        order = new Order();
        order.setId(ORDER_ID);
        order.setUser(owner);
        order.setStatus(OrderStatus.CANCELLED); // owner path stops before any Stripe call
        lenient().when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.of(order));
    }

    private void assertType(MessageType type, BaseException ex) {
        assertTrue(ex.getMessage().startsWith(type.getMessage()), "expected " + type + " but got: " + ex.getMessage());
    }

    private void assertUnauthorized(BaseException ex) {
        assertType(MessageType.UNAUTHORIZED, ex);
    }

    private DtoPaymentRequest request() {
        DtoPaymentRequest r = new DtoPaymentRequest();
        r.setOrderId(ORDER_ID);
        return r;
    }

    @Test
    void createPayment_foreignOrder_throwsUnauthorizedBeforeAnyWork() {
        BaseException ex = assertThrows(BaseException.class, () -> paymentService.createPayment(request(), OTHER_ID));
        assertUnauthorized(ex);
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void createPayment_owner_passesOwnershipCheck() {
        BaseException ex = assertThrows(BaseException.class, () -> paymentService.createPayment(request(), OWNER_ID));
        assertType(MessageType.ORDER_ALREADY_CANCELLED, ex);
    }

    @Test
    void createPaymentIntent_foreignOrder_throwsUnauthorizedBeforeAnyWork() {
        BaseException ex = assertThrows(BaseException.class, () -> paymentService.createPaymentIntent(ORDER_ID, OTHER_ID));
        assertUnauthorized(ex);
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void createPaymentIntent_owner_passesOwnershipCheck() {
        BaseException ex = assertThrows(BaseException.class, () -> paymentService.createPaymentIntent(ORDER_ID, OWNER_ID));
        assertType(MessageType.ORDER_ALREADY_CANCELLED, ex);
    }

    // ── idempotent payment intent: one open intent per order ───────────────

    private PaymentIntent stripeIntent(String id, String status) {
        PaymentIntent pi = mock(PaymentIntent.class);
        lenient().when(pi.getId()).thenReturn(id);
        lenient().when(pi.getStatus()).thenReturn(status);
        lenient().when(pi.getClientSecret()).thenReturn(id + "_secret");
        return pi;
    }

    private void pendingOrderWithOpenIntent(String intentId) {
        order.setStatus(OrderStatus.PENDING);
        order.setGrandTotal(new BigDecimal("10.00"));
        order.getUser().setEmail("buyer@test.com");
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTransactionKey(intentId);
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
    }

    @Test
    void createPaymentIntent_reusesTheOpenIntentInsteadOfCreatingASecondOne() {
        pendingOrderWithOpenIntent("pi_open");
        PaymentIntent open = stripeIntent("pi_open", "requires_payment_method");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_open")).thenReturn(open);

            DtoPaymentIntentResponse res = paymentService.createPaymentIntent(ORDER_ID, OWNER_ID);

            assertEquals("pi_open_secret", res.getClientSecret());
            stripe.verify(() -> PaymentIntent.create(any(PaymentIntentCreateParams.class)), never());
        }
    }

    @Test
    void createPaymentIntent_succeededIntentBeforeWebhook_throwsAlreadyCompleted() {
        pendingOrderWithOpenIntent("pi_paid");
        PaymentIntent paid = stripeIntent("pi_paid", "succeeded");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_paid")).thenReturn(paid);

            BaseException ex = assertThrows(BaseException.class,
                    () -> paymentService.createPaymentIntent(ORDER_ID, OWNER_ID));

            assertType(MessageType.PAYMENT_ALREADY_COMPLETED, ex);
            stripe.verify(() -> PaymentIntent.create(any(PaymentIntentCreateParams.class)), never());
        }
    }

    @Test
    void createPaymentIntent_canceledIntent_createsANewOne() {
        pendingOrderWithOpenIntent("pi_old");
        PaymentIntent canceled = stripeIntent("pi_old", "canceled");
        PaymentIntent fresh = stripeIntent("pi_new", "requires_payment_method");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve("pi_old")).thenReturn(canceled);
            stripe.when(() -> PaymentIntent.create(any(PaymentIntentCreateParams.class))).thenReturn(fresh);

            DtoPaymentIntentResponse res = paymentService.createPaymentIntent(ORDER_ID, OWNER_ID);

            assertEquals("pi_new_secret", res.getClientSecret());
        }
    }

    @Test
    void findPaymentByOrderId_foreignOrder_throwsUnauthorized() {
        BaseException ex = assertThrows(BaseException.class, () -> paymentService.findPaymentByOrderId(ORDER_ID, OTHER_ID));
        assertUnauthorized(ex);
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void findPaymentByOrderId_owner_queriesRepository() {
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.empty());
        BaseException ex = assertThrows(BaseException.class, () -> paymentService.findPaymentByOrderId(ORDER_ID, OWNER_ID));
        assertType(MessageType.NO_PAYMENT_FOUND_FOR_THIS_ORDER, ex);
        verify(paymentRepository).findByOrderId(ORDER_ID);
    }

    @Test
    void hasSuccessfulPayment_foreignOrder_throwsUnauthorized() {
        BaseException ex = assertThrows(BaseException.class, () -> paymentService.hasSuccessfulPayment(ORDER_ID, OTHER_ID));
        assertUnauthorized(ex);
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void hasSuccessfulPayment_owner_queriesRepository() {
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.empty());
        assertFalse(paymentService.hasSuccessfulPayment(ORDER_ID, OWNER_ID));
        verify(paymentRepository).findByOrderId(ORDER_ID);
    }

    @Test
    void findPaymentsByUserId_foreignUserId_throwsUnauthorized() {
        BaseException ex = assertThrows(BaseException.class,
                () -> paymentService.findPaymentsByUserId(OWNER_ID, OTHER_ID, new RestPageableRequest()));
        assertUnauthorized(ex);
        verifyNoInteractions(paymentRepository);
    }
}
