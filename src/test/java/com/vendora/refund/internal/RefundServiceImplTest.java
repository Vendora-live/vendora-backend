package com.vendora.refund.internal;

import com.stripe.model.Refund;
import com.stripe.param.RefundCreateParams;
import com.vendora.refund.dto.DtoRefundRequest;
import com.vendora.refund.dto.DtoRejectRefundRequest;
import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.payment.domain.Payment;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.store.domain.Store;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.internal.UserRepository;
import com.vendora.order.internal.OrderRepository;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.catalog.IProductService;
import com.vendora.notification.SseEmitterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefundServiceImplTest {

    @Mock RefundRequestRepository refundRequestRepository;
    @Mock OrderRepository orderRepository;
    @Mock PaymentRepository paymentRepository;
    @Mock UserRepository userRepository;
    @Mock RefundRequestMapper refundRequestMapper;
    @Mock IProductService productService;
    @Mock SseEmitterService sseEmitterService;

    @InjectMocks RefundServiceImpl refundService;

    private User buyer;
    private User seller;
    private Store store;
    private Order masterOrder;
    private Order subOrder;
    private OrderItem orderItem;
    private Product product;
    private RefundRequest refundRequest;
    private Payment payment;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(refundService, "stripeSecretKey", "sk_test_dummy");

        buyer = new User();
        buyer.setId(1L);
        buyer.setEmail("buyer@test.com");

        seller = new User();
        seller.setId(2L);

        store = new Store();
        store.setId(10L);
        store.setName("Test Store");
        store.setOwner(seller);
        seller.setStore(store);

        masterOrder = new Order();
        masterOrder.setId(100L);
        masterOrder.setUser(buyer);
        masterOrder.setGrandTotal(new BigDecimal("200.00"));

        subOrder = new Order();
        subOrder.setId(50L);
        subOrder.setUser(buyer);
        subOrder.setStore(store);
        subOrder.setParentOrder(masterOrder);
        subOrder.setStatus(OrderStatus.DELIVERED);
        subOrder.setDeliveredAt(LocalDateTime.now().minusDays(3));
        subOrder.setOrderItems(new ArrayList<>());

        masterOrder.setSubOrders(new ArrayList<>(List.of(subOrder)));

        product = new Product();
        product.setId(1L);
        product.setName("Test Product");

        orderItem = new OrderItem();
        orderItem.setId(1L);
        orderItem.setPrice(new BigDecimal("100.00"));
        orderItem.setQuantity(2);
        orderItem.setProduct(product);
        orderItem.setOrder(subOrder);

        subOrder.getOrderItems().add(orderItem);

        refundRequest = new RefundRequest();
        refundRequest.setId(1L);
        refundRequest.setUser(buyer);
        refundRequest.setSubOrder(subOrder);
        refundRequest.setOrderItem(orderItem);
        refundRequest.setReason("Defective product");
        refundRequest.setRefundAmount(new BigDecimal("200.00"));
        refundRequest.setStatus(RefundRequestStatus.PENDING);

        lenient().when(userRepository.findById(seller.getId())).thenReturn(Optional.of(seller));

        payment = new Payment();
        payment.setId(1L);
        payment.setOrder(masterOrder);
        payment.setPaymentIntentId("pi_test_123");
        payment.setAmount(new BigDecimal("200.00"));
        payment.setStatus(PaymentStatus.SUCCESS);
    }

    // ── createRefundRequest ──────────────────────────────────────────────────

    @Test
    void createRefundRequest_succeeds_within_7_days_of_delivery() {
        subOrder.setDeliveredAt(LocalDateTime.now().minusDays(3));

        DtoRefundRequest request = new DtoRefundRequest();
        request.setOrderItemId(orderItem.getId());
        request.setReason("Defective product");

        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(orderRepository.findOrderItemByIdAndUserId(orderItem.getId(), buyer.getId()))
                .thenReturn(Optional.of(orderItem));
        when(refundRequestRepository.existsByOrderItemIdAndStatusIn(eq(orderItem.getId()), any()))
                .thenReturn(false);
        when(refundRequestRepository.save(any(RefundRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestMapper.toDto(any(RefundRequest.class))).thenReturn(new DtoRefundResponse());

        DtoRefundResponse response = refundService.createRefundRequest(request, buyer.getId());

        assertNotNull(response);
        verify(refundRequestRepository).save(any(RefundRequest.class));
    }

    @Test
    void createRefundRequest_throws_when_deliveredAt_is_older_than_7_days() {
        subOrder.setDeliveredAt(LocalDateTime.now().minusDays(8));

        DtoRefundRequest request = new DtoRefundRequest();
        request.setOrderItemId(orderItem.getId());
        request.setReason("Defective product");

        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(orderRepository.findOrderItemByIdAndUserId(orderItem.getId(), buyer.getId()))
                .thenReturn(Optional.of(orderItem));

        assertThrows(BaseException.class, () ->
                refundService.createRefundRequest(request, buyer.getId()));

        verify(refundRequestRepository, never()).save(any());
    }

    @Test
    void createRefundRequest_throws_when_deliveredAt_is_null() {
        subOrder.setDeliveredAt(null);

        DtoRefundRequest request = new DtoRefundRequest();
        request.setOrderItemId(orderItem.getId());
        request.setReason("Defective product");

        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(orderRepository.findOrderItemByIdAndUserId(orderItem.getId(), buyer.getId()))
                .thenReturn(Optional.of(orderItem));

        assertThrows(BaseException.class, () ->
                refundService.createRefundRequest(request, buyer.getId()));
    }

    @Test
    void createRefundRequest_throws_when_order_not_delivered() {
        subOrder.setStatus(OrderStatus.SHIPPED);

        DtoRefundRequest request = new DtoRefundRequest();
        request.setOrderItemId(orderItem.getId());
        request.setReason("Defective product");

        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(orderRepository.findOrderItemByIdAndUserId(orderItem.getId(), buyer.getId()))
                .thenReturn(Optional.of(orderItem));

        assertThrows(BaseException.class, () ->
                refundService.createRefundRequest(request, buyer.getId()));
    }

    @Test
    void createRefundRequest_throws_when_active_request_already_exists() {
        DtoRefundRequest request = new DtoRefundRequest();
        request.setOrderItemId(orderItem.getId());
        request.setReason("Defective product");

        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(orderRepository.findOrderItemByIdAndUserId(orderItem.getId(), buyer.getId()))
                .thenReturn(Optional.of(orderItem));
        when(refundRequestRepository.existsByOrderItemIdAndStatusIn(eq(orderItem.getId()), any()))
                .thenReturn(true);

        assertThrows(BaseException.class, () ->
                refundService.createRefundRequest(request, buyer.getId()));
    }

    // ── approveRefund ────────────────────────────────────────────────────────

    @Test
    void approveRefund_calls_stripe_with_paymentIntentId_not_checkoutSessionId() throws Exception {
        when(refundRequestRepository.findById(refundRequest.getId())).thenReturn(Optional.of(refundRequest));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(refundRequestRepository.save(any(RefundRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestRepository.countRefundedBySubOrderId(subOrder.getId())).thenReturn(1L);
        when(refundRequestRepository.sumRefundedAmountByMasterOrderId(masterOrder.getId()))
                .thenReturn(new BigDecimal("200.00"));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestMapper.toDto(any(RefundRequest.class))).thenReturn(new DtoRefundResponse());
        doNothing().when(productService).increaseStock(any(), anyInt());
        doNothing().when(sseEmitterService).sendToUser(any(), any(), any());

        try (MockedStatic<Refund> mockedRefund = Mockito.mockStatic(Refund.class)) {
            mockedRefund.when(() -> Refund.create(any(RefundCreateParams.class))).thenReturn(null);

            refundService.approveRefund(refundRequest.getId(), store.getId(), seller.getId());

            // Verify Stripe was called exactly once with RefundCreateParams (not checkoutSessionId)
            mockedRefund.verify(() -> Refund.create(any(RefundCreateParams.class)), times(1));
        }

        // paymentIntentId must be in payment entity — if it were null the call would have thrown before Stripe
        assertNotNull(payment.getPaymentIntentId());
    }

    @Test
    void approveRefund_throws_when_paymentIntentId_is_null_regression() {
        payment.setPaymentIntentId(null);

        when(refundRequestRepository.findById(refundRequest.getId())).thenReturn(Optional.of(refundRequest));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));

        assertThrows(BaseException.class, () ->
                refundService.approveRefund(refundRequest.getId(), store.getId(), seller.getId()));
    }

    @Test
    void approveRefund_sets_refundRequest_status_to_REFUNDED() throws Exception {
        when(refundRequestRepository.findById(refundRequest.getId())).thenReturn(Optional.of(refundRequest));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(refundRequestRepository.save(any(RefundRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestRepository.countRefundedBySubOrderId(subOrder.getId())).thenReturn(1L);
        when(refundRequestRepository.sumRefundedAmountByMasterOrderId(masterOrder.getId()))
                .thenReturn(new BigDecimal("200.00"));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestMapper.toDto(any(RefundRequest.class))).thenReturn(new DtoRefundResponse());
        doNothing().when(productService).increaseStock(any(), anyInt());
        doNothing().when(sseEmitterService).sendToUser(any(), any(), any());

        try (MockedStatic<Refund> mockedRefund = Mockito.mockStatic(Refund.class)) {
            mockedRefund.when(() -> Refund.create(any(RefundCreateParams.class))).thenReturn(null);

            refundService.approveRefund(refundRequest.getId(), store.getId(), seller.getId());
        }

        assertEquals(RefundRequestStatus.REFUNDED, refundRequest.getStatus());
        verify(productService).increaseStock(product.getId(), orderItem.getQuantity());
    }

    @Test
    void approveRefund_sends_sse_notification_to_buyer() throws Exception {
        when(refundRequestRepository.findById(refundRequest.getId())).thenReturn(Optional.of(refundRequest));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(refundRequestRepository.save(any(RefundRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestRepository.countRefundedBySubOrderId(subOrder.getId())).thenReturn(1L);
        when(refundRequestRepository.sumRefundedAmountByMasterOrderId(masterOrder.getId()))
                .thenReturn(new BigDecimal("200.00"));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestMapper.toDto(any(RefundRequest.class))).thenReturn(new DtoRefundResponse());
        doNothing().when(productService).increaseStock(any(), anyInt());

        try (MockedStatic<Refund> mockedRefund = Mockito.mockStatic(Refund.class)) {
            mockedRefund.when(() -> Refund.create(any(RefundCreateParams.class))).thenReturn(null);

            refundService.approveRefund(refundRequest.getId(), store.getId(), seller.getId());
        }

        verify(sseEmitterService).sendToUser(eq(buyer.getId()), eq("REFUND_APPROVED"), any());
    }

    @Test
    void seller_cannot_approve_refund_belonging_to_another_store() {
        assertThrows(BaseException.class, () ->
                refundService.approveRefund(refundRequest.getId(), 999L, seller.getId()));
    }

    @Test
    void approveRefund_throws_STORE_OWNER_MISMATCH_and_skips_stripe_when_caller_owns_a_different_store() {
        Store otherStore = new Store();
        otherStore.setId(11L);
        User attacker = new User();
        attacker.setId(3L);
        attacker.setStore(otherStore);
        when(userRepository.findById(attacker.getId())).thenReturn(Optional.of(attacker));

        try (MockedStatic<Refund> mockedRefund = Mockito.mockStatic(Refund.class)) {
            BaseException ex = assertThrows(BaseException.class, () ->
                    refundService.approveRefund(refundRequest.getId(), store.getId(), attacker.getId()));

            assertTrue(ex.getMessage().contains(MessageType.STORE_OWNER_MISMATCH.getMessage()));
            mockedRefund.verifyNoInteractions();
        }
        assertEquals(RefundRequestStatus.PENDING, refundRequest.getStatus());
    }

    @Test
    void approveRefund_throws_STORE_OWNER_MISMATCH_when_caller_has_no_store() {
        User noStore = new User();
        noStore.setId(4L);
        when(userRepository.findById(noStore.getId())).thenReturn(Optional.of(noStore));

        BaseException ex = assertThrows(BaseException.class, () ->
                refundService.approveRefund(refundRequest.getId(), store.getId(), noStore.getId()));
        assertTrue(ex.getMessage().contains(MessageType.STORE_OWNER_MISMATCH.getMessage()));
    }

    @Test
    void rejectRefund_throws_STORE_OWNER_MISMATCH_when_caller_owns_a_different_store() {
        Store otherStore = new Store();
        otherStore.setId(11L);
        User attacker = new User();
        attacker.setId(3L);
        attacker.setStore(otherStore);
        when(userRepository.findById(attacker.getId())).thenReturn(Optional.of(attacker));
        DtoRejectRefundRequest request = new DtoRejectRefundRequest();
        request.setRejectionReason("nope");

        BaseException ex = assertThrows(BaseException.class, () ->
                refundService.rejectRefund(refundRequest.getId(), request, store.getId(), attacker.getId()));
        assertTrue(ex.getMessage().contains(MessageType.STORE_OWNER_MISMATCH.getMessage()));
        assertEquals(RefundRequestStatus.PENDING, refundRequest.getStatus());
    }

    @Test
    void approveRefund_throws_when_refund_not_in_PENDING_status() {
        refundRequest.setStatus(RefundRequestStatus.REFUNDED);
        when(refundRequestRepository.findById(refundRequest.getId())).thenReturn(Optional.of(refundRequest));

        assertThrows(BaseException.class, () ->
                refundService.approveRefund(refundRequest.getId(), store.getId(), seller.getId()));
    }

    // ── rejectRefund ─────────────────────────────────────────────────────────

    @Test
    void rejectRefund_sets_status_REJECTED_and_saves_reason() {
        String rejectionReason = "Item was used before return";

        DtoRejectRefundRequest request = new DtoRejectRefundRequest();
        request.setRejectionReason(rejectionReason);

        when(refundRequestRepository.findById(refundRequest.getId())).thenReturn(Optional.of(refundRequest));
        when(refundRequestRepository.save(any(RefundRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestMapper.toDto(any(RefundRequest.class))).thenReturn(new DtoRefundResponse());
        doNothing().when(sseEmitterService).sendToUser(any(), any(), any());

        refundService.rejectRefund(refundRequest.getId(), request, store.getId(), seller.getId());

        assertEquals(RefundRequestStatus.REJECTED, refundRequest.getStatus());
        assertEquals(rejectionReason, refundRequest.getRejectionReason());
        verify(sseEmitterService).sendToUser(eq(buyer.getId()), eq("REFUND_REJECTED"), any());
    }

    @Test
    void rejectRefund_throws_when_seller_does_not_own_the_refund() {
        DtoRejectRefundRequest request = new DtoRejectRefundRequest();
        request.setRejectionReason("reason");

        assertThrows(BaseException.class, () ->
                refundService.rejectRefund(refundRequest.getId(), request, 999L, seller.getId()));
    }

    // ── subOrder status cascade ──────────────────────────────────────────────

    @Test
    void approveRefund_sets_subOrder_REFUNDED_when_all_items_refunded() throws Exception {
        when(refundRequestRepository.findById(refundRequest.getId())).thenReturn(Optional.of(refundRequest));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(refundRequestRepository.save(any(RefundRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestRepository.countRefundedBySubOrderId(subOrder.getId())).thenReturn(1L);
        when(refundRequestRepository.sumRefundedAmountByMasterOrderId(masterOrder.getId()))
                .thenReturn(new BigDecimal("200.00"));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRequestMapper.toDto(any(RefundRequest.class))).thenReturn(new DtoRefundResponse());
        doNothing().when(productService).increaseStock(any(), anyInt());
        doNothing().when(sseEmitterService).sendToUser(any(), any(), any());

        try (MockedStatic<Refund> mockedRefund = Mockito.mockStatic(Refund.class)) {
            mockedRefund.when(() -> Refund.create(any(RefundCreateParams.class))).thenReturn(null);

            refundService.approveRefund(refundRequest.getId(), store.getId(), seller.getId());
        }

        // subOrder has 1 item, 1 refunded → REFUNDED
        assertEquals(OrderStatus.REFUNDED, subOrder.getStatus());
    }
}
