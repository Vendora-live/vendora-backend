package com.vendora.order.internal;

import com.vendora.order.domain.OrderTestStates;
import com.vendora.order.dto.DtoOrder;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.payment.domain.Payment;
import com.vendora.store.domain.Store;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IAddressService;
import com.vendora.account.IUserService;
import com.vendora.coupon.ICouponService;
import com.vendora.payment.PaymentRecords;
import com.vendora.store.IStoreService;
import com.vendora.cart.ICartService;
import com.vendora.catalog.IProductService;
import com.vendora.notification.IEmailService;
import com.vendora.notification.SseEmitterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock OrderRepository orderRepository;
    @Mock ICartService cartService;
    @Mock IProductService productService;
    @Mock IUserService userService;
    @Mock IStoreService storeService;
    @Mock PaymentRecords paymentRecords;
    @Mock IAddressService addressService;
    @Mock ICouponService couponService;
    @Mock com.vendora.coupon.CouponReservation couponReservation;
    @Mock com.vendora.payment.PaymentReconciler paymentReconciler;
    @Mock IEmailService emailService;
    @Mock OrderMapper orderMapper;
    @Mock SseEmitterService sseEmitterService;

    @InjectMocks OrderServiceImpl orderService;

    private User user;
    private Store store;
    private Order masterOrder;
    private Order subOrder1;
    private Order subOrder2;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setEmail("buyer@test.com");

        store = new Store();
        store.setId(10L);
        store.setOwner(user);

        masterOrder = new Order();
        masterOrder.setId(100L);
        masterOrder.setUser(user);
        OrderTestStates.withStatus(masterOrder, OrderStatus.PENDING);
        masterOrder.setSubOrders(new ArrayList<>());

        subOrder1 = new Order();
        subOrder1.setId(1L);
        OrderTestStates.withStatus(subOrder1, OrderStatus.PAID);
        subOrder1.setStore(store);
        subOrder1.setParentOrder(masterOrder);
        subOrder1.setUser(user);
        subOrder1.setOrderItems(new ArrayList<>());

        subOrder2 = new Order();
        subOrder2.setId(2L);
        OrderTestStates.withStatus(subOrder2, OrderStatus.PENDING);
        subOrder2.setStore(store);
        subOrder2.setParentOrder(masterOrder);
        subOrder2.setUser(user);
        subOrder2.setOrderItems(new ArrayList<>());

        masterOrder.getSubOrders().add(subOrder1);
        masterOrder.getSubOrders().add(subOrder2);
    }

    // ── findOrderById access control ────────────────────────────────────────

    private User sellerOfSubOrders() {
        User seller = new User();
        seller.setId(50L);
        store.setOwner(seller);
        return seller;
    }

    @Test
    void sellerOfOneSubOrderCannotViewMasterOrder() {
        User seller = sellerOfSubOrders();
        when(orderRepository.findById(100L)).thenReturn(Optional.of(masterOrder));

        BaseException ex = assertThrows(BaseException.class,
                () -> orderService.findOrderById(100L, seller.getId(), false));

        assertEquals(MessageType.UNAUTHORIZED, ex.getMessageType());
    }

    @Test
    void sellerCanViewOwnSubOrder() {
        User seller = sellerOfSubOrders();
        DtoOrder dto = new DtoOrder();
        when(orderRepository.findById(1L)).thenReturn(Optional.of(subOrder1));
        when(orderMapper.toDto(subOrder1)).thenReturn(dto);

        assertSame(dto, orderService.findOrderById(1L, seller.getId(), false));
    }

    @Test
    void buyerCanViewMasterOrder() {
        DtoOrder dto = new DtoOrder();
        when(orderRepository.findById(100L)).thenReturn(Optional.of(masterOrder));
        when(orderMapper.toDto(masterOrder)).thenReturn(dto);

        assertSame(dto, orderService.findOrderById(100L, user.getId(), false));
    }

    // ── cancelOrder ──────────────────────────────────────────────────────────

    @Test
    void cancelOrder_sets_status_CANCELLED_and_restocks_items() {
        Product product = new Product();
        product.setId(1L);

        OrderItem item = new OrderItem();
        item.setId(1L);
        item.setQuantity(2);
        item.setPrice(BigDecimal.TEN);
        item.setProduct(product);
        item.setOrder(subOrder1);

        OrderTestStates.withStatus(masterOrder, OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();
        masterOrder.getSubOrders().add(subOrder1);
        subOrder1.getOrderItems().add(item);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRecords.findByOrderId(masterOrder.getId())).thenReturn(Optional.empty());
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(emailService).sendOrderCancellationEmail(any(), any(), any(), any());

        orderService.cancelOrder(masterOrder.getId(), user.getId());

        assertEquals(OrderStatus.CANCELLED, masterOrder.getStatus());
        verify(productService).increaseStock(product.getId(), item.getQuantity());
    }

    @Test
    void cancelOrder_throws_when_order_not_in_PENDING_status() {
        OrderTestStates.withStatus(masterOrder, OrderStatus.PAID);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));

        assertThrows(BaseException.class, () ->
                orderService.cancelOrder(masterOrder.getId(), user.getId()));
    }

    @Test
    void cancelOrder_throws_when_user_does_not_own_order() {
        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));

        assertThrows(BaseException.class, () ->
                orderService.cancelOrder(masterOrder.getId(), 999L));
    }

    @Test
    void cancelOrder_sets_payment_FAILED_when_payment_exists() throws Exception {
        OrderTestStates.withStatus(masterOrder, OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();

        Payment payment = new Payment();
        payment.setId(1L);
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRecords.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRecords.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(emailService).sendOrderCancellationEmail(any(), any(), any(), any());
        when(paymentReconciler.closeIfUnpaid(payment)).thenReturn(true);

        orderService.cancelOrder(masterOrder.getId(), user.getId());

        assertEquals(PaymentStatus.FAILED, payment.getStatus());
        verify(paymentRecords).save(payment);
        verify(paymentReconciler).closeIfUnpaid(payment); // open Stripe payment closed first
    }

    // Lost webhook: Stripe has the money but the order still looks PENDING here.
    @Test
    void cancelOrder_refuses_when_stripe_already_charged_the_card() throws Exception {
        OrderTestStates.withStatus(masterOrder, OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();
        Payment payment = new Payment();
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRecords.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment)).thenReturn(false); // marked PAID instead

        BaseException ex = assertThrows(BaseException.class, () ->
                orderService.cancelOrder(masterOrder.getId(), user.getId()));

        assertTrue(ex.getMessage().startsWith(MessageType.ORDER_CANNOT_BE_CANCELLED.getMessage()));
        assertEquals(OrderStatus.PENDING, masterOrder.getStatus());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        verifyNoInteractions(productService, emailService, couponReservation);
    }

    @Test
    void cancelOrder_refuses_when_stripe_cannot_be_reached() throws Exception {
        OrderTestStates.withStatus(masterOrder, OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();
        Payment payment = new Payment();
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRecords.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(paymentReconciler.closeIfUnpaid(payment))
                .thenThrow(new com.stripe.exception.ApiConnectionException("stripe down"));

        assertThrows(BaseException.class, () ->
                orderService.cancelOrder(masterOrder.getId(), user.getId()));
        assertEquals(OrderStatus.PENDING, masterOrder.getStatus());
    }

    // ── findOrderById ownership ─────────────────────────────────────────────

    private User userWithId(Long id) {
        User u = new User();
        u.setId(id);
        return u;
    }

    @Test
    void findOrderById_owner_can_read() {
        when(orderRepository.findById(100L)).thenReturn(Optional.of(masterOrder));
        DtoOrder dto = new DtoOrder();
        when(orderMapper.toDto(masterOrder)).thenReturn(dto);

        assertSame(dto, orderService.findOrderById(100L, user.getId(), false));
    }

    @Test
    void findOrderById_other_individual_is_unauthorized() {
        when(orderRepository.findById(100L)).thenReturn(Optional.of(masterOrder));

        BaseException ex = assertThrows(BaseException.class, () ->
                orderService.findOrderById(100L, 999L, false));
        assertNotNull(ex.getMessage());
        verify(orderMapper, never()).toDto(any());
    }

    @Test
    void findOrderById_corporate_store_owner_cannot_read_master_order() {
        User buyer = userWithId(50L);
        masterOrder.setUser(buyer);
        when(orderRepository.findById(100L)).thenReturn(Optional.of(masterOrder));

        // store owner is `user` (id 1) of the sub-orders only; master has no store
        assertThrows(BaseException.class, () ->
                orderService.findOrderById(100L, user.getId(), false));
        verify(orderMapper, never()).toDto(any());
    }

    @Test
    void findOrderById_corporate_store_owner_can_read_sub_order() {
        User buyer = userWithId(50L);
        subOrder1.setUser(buyer);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(subOrder1));
        DtoOrder dto = new DtoOrder();
        when(orderMapper.toDto(subOrder1)).thenReturn(dto);

        assertSame(dto, orderService.findOrderById(1L, user.getId(), false));
    }

    @Test
    void findOrderById_corporate_of_another_store_is_unauthorized() {
        masterOrder.setUser(userWithId(50L));
        when(orderRepository.findById(100L)).thenReturn(Optional.of(masterOrder));

        assertThrows(BaseException.class, () ->
                orderService.findOrderById(100L, 777L, false));
        verify(orderMapper, never()).toDto(any());
    }

    @Test
    void findOrderById_admin_can_read_any_order() {
        masterOrder.setUser(userWithId(50L));
        when(orderRepository.findById(100L)).thenReturn(Optional.of(masterOrder));
        DtoOrder dto = new DtoOrder();
        when(orderMapper.toDto(masterOrder)).thenReturn(dto);

        assertSame(dto, orderService.findOrderById(100L, 888L, true));
    }
}
