package com.vendora.payment.internal;

import com.vendora.order.domain.OrderTestStates;
import com.vendora.payment.dto.DtoPaymentRequest;
import com.vendora.payment.dto.DtoPaymentIntentResponse;
import com.vendora.order.domain.Order;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.order.IOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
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
    @Mock IOrderService orderService;
    @Mock PaymentMapper paymentMapper;
    @Mock com.vendora.payment.PaymentReconciler paymentReconciler;

    @Mock com.vendora.payment.PaymentCompletion paymentCompletion;
    @Mock com.vendora.payment.PaymentRecords paymentRecords;
    @Mock PaymentGateways gateways;
    @Mock PaymentGateway gateway;
    private PaymentServiceImpl paymentService;

    private Order order;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentServiceImpl(paymentRepository, mock(PaymentPageRepository.class), paymentRecords, orderService, paymentMapper,
                paymentReconciler, paymentCompletion, gateways,
                mock(org.springframework.transaction.PlatformTransactionManager.class), "http://localhost:4200");
        User owner = new User();
        owner.setId(OWNER_ID);
        order = new Order();
        order.setId(ORDER_ID);
        order.setUser(owner);
        OrderTestStates.withStatus(order, OrderStatus.CANCELLED); // owner path stops before any Stripe call
        order.setAddress(new com.vendora.account.domain.Address());
        lenient().when(gateways.available()).thenReturn(java.util.List.of(PaymentProvider.STRIPE));
        lenient().when(orderService.findEntityOrderById(ORDER_ID)).thenReturn(order);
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

    @Test
    void createPayment_subOrderId_isNotFoundAndNothingIsCreated() {
        Order sub = new Order();
        sub.setId(77L);
        sub.setUser(order.getUser());
        sub.setParentOrder(order);
        OrderTestStates.withStatus(sub, OrderStatus.PENDING);
        when(orderService.findEntityOrderById(77L)).thenReturn(sub);
        DtoPaymentRequest r = new DtoPaymentRequest();
        r.setOrderId(77L);

        BaseException ex = assertThrows(BaseException.class, () -> paymentService.createPayment(r, OWNER_ID));

        assertEquals(MessageType.ORDER_NOT_FOUND, ex.getMessageType());
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void createPaymentIntent_subOrderId_isNotFoundAndNothingIsCreated() {
        Order sub = new Order();
        sub.setId(77L);
        sub.setUser(order.getUser());
        sub.setParentOrder(order);
        OrderTestStates.withStatus(sub, OrderStatus.PENDING);
        when(orderService.findEntityOrderById(77L)).thenReturn(sub);

        BaseException ex = assertThrows(BaseException.class, () -> paymentService.createPaymentIntent(77L, OWNER_ID));

        assertEquals(MessageType.ORDER_NOT_FOUND, ex.getMessageType());
        verifyNoInteractions(paymentRepository);
    }

    // ── one open attempt per order ───────────────────────────────────────────

    private static ProviderPayment found(ProviderPayment.Status status, String ref, String clientSecret) {
        return new ProviderPayment(status, ref, null, new BigDecimal("10.00"), "TRY", clientSecret);
    }

    private Payment payableOrderWithAttempt(String ref) {
        OrderTestStates.withStatus(order, OrderStatus.PENDING);
        order.setGrandTotal(new BigDecimal("10.00"));
        order.getUser().setEmail("buyer@test.com");
        Payment payment = new Payment();
        payment.setId(5L);
        payment.setOrder(order);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTransactionKey(ref);
        when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        lenient().when(gateways.get(PaymentProvider.STRIPE)).thenReturn(gateway);
        lenient().when(orderService.lockMasterOrder(ORDER_ID)).thenReturn(order);
        lenient().when(paymentRecords.findCurrent(ORDER_ID)).thenReturn(Optional.of(payment));
        return payment;
    }

    @Test
    void createPaymentIntent_continues_the_open_intent_instead_of_creating_a_second_one() {
        Payment payment = payableOrderWithAttempt("pi_open");
        when(paymentReconciler.check(payment)).thenReturn(found(ProviderPayment.Status.OPEN, "pi_open", "secret"));

        DtoPaymentIntentResponse res = paymentService.createPaymentIntent(ORDER_ID, OWNER_ID);

        assertEquals("secret", res.getClientSecret());
        assertEquals("pi_open", res.getPaymentIntentId());
        verifyNoInteractions(gateway);
    }

    @Test
    void newAttemptClosesOldSession() {
        Payment payment = payableOrderWithAttempt("cs_old");
        ProviderPayment open = found(ProviderPayment.Status.OPEN, "cs_old", null);
        when(paymentReconciler.check(payment)).thenReturn(open);
        when(paymentReconciler.closeIfUnpaid(payment, open)).thenReturn(true);
        when(gateway.start(any())).thenReturn(new StartedPayment("pi_new", null, "secret_new", null));

        assertEquals("secret_new", paymentService.createPaymentIntent(ORDER_ID, OWNER_ID).getClientSecret());

        InOrder steps = inOrder(paymentReconciler, gateway);
        steps.verify(paymentReconciler).closeIfUnpaid(payment, open);
        steps.verify(gateway).start(any());
        assertEquals("pi_new", payment.getTransactionKey());
    }

    @Test
    void no_second_attempt_when_the_first_one_was_paid_or_is_processing() {
        Payment payment = payableOrderWithAttempt("cs_paid");
        ProviderPayment paid = found(ProviderPayment.Status.PAID, "cs_paid", null);
        when(paymentReconciler.check(payment)).thenReturn(paid);
        when(paymentReconciler.closeIfUnpaid(payment, paid)).thenReturn(false);

        assertType(MessageType.PAYMENT_ALREADY_COMPLETED,
                assertThrows(BaseException.class, () -> paymentService.createPayment(request(), OWNER_ID)));
        assertType(MessageType.PAYMENT_ALREADY_COMPLETED,
                assertThrows(BaseException.class, () -> paymentService.createPaymentIntent(ORDER_ID, OWNER_ID)));

        verifyNoInteractions(gateway);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void an_order_cancelled_while_the_page_was_opened_leaves_no_payable_page() {
        Payment payment = payableOrderWithAttempt("cs_old");
        payment.setStatus(PaymentStatus.FAILED);
        when(gateway.start(any())).thenAnswer(inv -> {
            OrderTestStates.withStatus(order, OrderStatus.CANCELLED);
            return new StartedPayment("cs_new", "https://pay", null, null);
        });

        assertType(MessageType.ORDER_ALREADY_CANCELLED,
                assertThrows(BaseException.class, () -> paymentService.createPayment(request(), OWNER_ID)));

        verify(gateway).close("cs_new");
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void a_provider_that_is_not_set_up_is_refused_before_anything_happens() {
        DtoPaymentRequest r = request();
        r.setProvider(PaymentProvider.IYZICO);

        assertType(MessageType.PAYMENT_METHOD_NOT_AVAILABLE,
                assertThrows(BaseException.class, () -> paymentService.createPayment(r, OWNER_ID)));

        verifyNoInteractions(paymentRepository, gateway);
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
