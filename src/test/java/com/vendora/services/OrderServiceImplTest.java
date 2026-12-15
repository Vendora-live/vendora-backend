package com.vendora.services;

import com.vendora.dto.response.DtoOrder;
import com.vendora.entities.*;
import com.vendora.enums.OrderStatus;
import com.vendora.enums.PaymentStatus;
import com.vendora.exception.BaseException;
import com.vendora.exception.MessageType;
import com.vendora.mapper.OrderMapper;
import com.vendora.repositories.*;
import com.vendora.services.impl.OrderServiceImpl;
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
    @Mock UserRepository userRepository;
    @Mock StoreRepository storeRepository;
    @Mock PaymentRepository paymentRepository;
    @Mock AddressRepository addressRepository;
    @Mock CouponRepository couponRepository;
    @Mock com.vendora.services.impl.CouponReservation couponReservation;
    @Mock com.vendora.services.impl.PaymentReconciler paymentReconciler;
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
        masterOrder.setStatus(OrderStatus.PENDING);
        masterOrder.setSubOrders(new ArrayList<>());

        subOrder1 = new Order();
        subOrder1.setId(1L);
        subOrder1.setStatus(OrderStatus.PAID);
        subOrder1.setStore(store);
        subOrder1.setParentOrder(masterOrder);
        subOrder1.setUser(user);
        subOrder1.setOrderItems(new ArrayList<>());

        subOrder2 = new Order();
        subOrder2.setId(2L);
        subOrder2.setStatus(OrderStatus.PENDING);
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

    // ── updateMasterOrderStatus via updateSubOrderStatus ────────────────────

    @Test
    void masterOrder_status_becomes_PAID_when_all_subOrders_are_PAID() {
        subOrder1.setStatus(OrderStatus.PAID);
        // subOrder2 will be updated to PAID via updateSubOrderStatus

        when(orderRepository.findById(2L)).thenReturn(Optional.of(subOrder2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderMapper.toDto(any(Order.class))).thenReturn(new DtoOrder());

        orderService.updateSubOrderStatus(2L, OrderStatus.PAID, store.getId());

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(captor.capture());

        Order savedMaster = captor.getAllValues().stream()
                .filter(o -> o.getId().equals(masterOrder.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(OrderStatus.PAID, savedMaster.getStatus());
    }

    @Test
    void masterOrder_status_becomes_PARTIALLY_SHIPPED_when_one_subOrder_shipped() {
        subOrder1.setStatus(OrderStatus.PAID);
        // subOrder2 will be SHIPPED → mixed statuses → PARTIALLY_SHIPPED

        when(orderRepository.findById(2L)).thenReturn(Optional.of(subOrder2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderMapper.toDto(any(Order.class))).thenReturn(new DtoOrder());

        orderService.updateSubOrderStatus(2L, OrderStatus.SHIPPED, store.getId());

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(captor.capture());

        Order savedMaster = captor.getAllValues().stream()
                .filter(o -> o.getId().equals(masterOrder.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(OrderStatus.PARTIALLY_SHIPPED, savedMaster.getStatus());
    }

    @Test
    void masterOrder_status_becomes_DELIVERED_when_all_subOrders_delivered() {
        subOrder1.setStatus(OrderStatus.DELIVERED);
        subOrder1.setDeliveredAt(LocalDateTime.now().minusHours(1));

        when(orderRepository.findById(2L)).thenReturn(Optional.of(subOrder2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderMapper.toDto(any(Order.class))).thenReturn(new DtoOrder());

        orderService.updateSubOrderStatus(2L, OrderStatus.DELIVERED, store.getId());

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(captor.capture());

        Order savedMaster = captor.getAllValues().stream()
                .filter(o -> o.getId().equals(masterOrder.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(OrderStatus.DELIVERED, savedMaster.getStatus());
    }

    @Test
    void deliveredAt_is_set_when_subOrder_marked_DELIVERED() {
        when(orderRepository.findById(2L)).thenReturn(Optional.of(subOrder2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderMapper.toDto(any(Order.class))).thenReturn(new DtoOrder());

        orderService.updateSubOrderStatus(2L, OrderStatus.DELIVERED, store.getId());

        assertNotNull(subOrder2.getDeliveredAt());
        assertTrue(subOrder2.getDeliveredAt().isBefore(LocalDateTime.now().plusSeconds(1)));
    }

    @Test
    void masterOrder_status_becomes_CANCELLED_when_all_subOrders_cancelled() {
        subOrder1.setStatus(OrderStatus.CANCELLED);

        when(orderRepository.findById(2L)).thenReturn(Optional.of(subOrder2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderMapper.toDto(any(Order.class))).thenReturn(new DtoOrder());

        orderService.updateSubOrderStatus(2L, OrderStatus.CANCELLED, store.getId());

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(captor.capture());

        Order savedMaster = captor.getAllValues().stream()
                .filter(o -> o.getId().equals(masterOrder.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(OrderStatus.CANCELLED, savedMaster.getStatus());
    }

    @Test
    void masterOrder_status_becomes_PARTIALLY_DELIVERED_when_one_subOrder_delivered() {
        subOrder1.setStatus(OrderStatus.SHIPPED);

        when(orderRepository.findById(2L)).thenReturn(Optional.of(subOrder2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderMapper.toDto(any(Order.class))).thenReturn(new DtoOrder());

        orderService.updateSubOrderStatus(2L, OrderStatus.DELIVERED, store.getId());

        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(captor.capture());

        Order savedMaster = captor.getAllValues().stream()
                .filter(o -> o.getId().equals(masterOrder.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(OrderStatus.PARTIALLY_DELIVERED, savedMaster.getStatus());
    }

    // ── Security / Authorization ─────────────────────────────────────────────

    @Test
    void updateSubOrderStatus_throws_when_store_does_not_match() {
        when(orderRepository.findById(2L)).thenReturn(Optional.of(subOrder2));

        assertThrows(BaseException.class, () ->
                orderService.updateSubOrderStatus(2L, OrderStatus.SHIPPED, 999L));
    }

    @Test
    void updateSubOrderStatus_throws_when_order_not_found() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(BaseException.class, () ->
                orderService.updateSubOrderStatus(99L, OrderStatus.SHIPPED, store.getId()));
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

        masterOrder.setStatus(OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();
        masterOrder.getSubOrders().add(subOrder1);
        subOrder1.getOrderItems().add(item);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.empty());
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(emailService).sendOrderCancellationEmail(any(), any(), any(), any());

        orderService.cancelOrder(masterOrder.getId(), user.getId());

        assertEquals(OrderStatus.CANCELLED, masterOrder.getStatus());
        verify(productService).increaseStock(product.getId(), item.getQuantity());
    }

    @Test
    void cancelOrder_throws_when_order_not_in_PENDING_status() {
        masterOrder.setStatus(OrderStatus.PAID);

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
        masterOrder.setStatus(OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();

        Payment payment = new Payment();
        payment.setId(1L);
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(emailService).sendOrderCancellationEmail(any(), any(), any(), any());
        when(paymentReconciler.closeIfUnpaid(payment)).thenReturn(true);

        orderService.cancelOrder(masterOrder.getId(), user.getId());

        assertEquals(PaymentStatus.FAILED, payment.getStatus());
        verify(paymentRepository).save(payment);
        verify(paymentReconciler).closeIfUnpaid(payment); // open Stripe payment closed first
    }

    // Lost webhook: Stripe has the money but the order still looks PENDING here.
    @Test
    void cancelOrder_refuses_when_stripe_already_charged_the_card() throws Exception {
        masterOrder.setStatus(OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();
        Payment payment = new Payment();
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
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
        masterOrder.setStatus(OrderStatus.PENDING);
        masterOrder.getSubOrders().clear();
        Payment payment = new Payment();
        payment.setStatus(PaymentStatus.PENDING);

        when(orderRepository.findById(masterOrder.getId())).thenReturn(Optional.of(masterOrder));
        when(paymentRepository.findByOrderId(masterOrder.getId())).thenReturn(Optional.of(payment));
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
