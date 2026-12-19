package com.vendora.order.internal;

import com.vendora.order.domain.OrderTestStates;
import com.vendora.order.dto.DtoOrder;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.store.domain.Store;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IAddressService;
import com.vendora.account.IUserService;
import com.vendora.coupon.ICouponService;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock OrderRepository orderRepository;
    @Mock ICartService cartService;
    @Mock IProductService productService;
    @Mock IUserService userService;
    @Mock IStoreService storeService;
    @Mock IAddressService addressService;
    @Mock ICouponService couponService;
    @Mock com.vendora.coupon.CouponReservation couponReservation;
    @Mock IEmailService emailService;
    @Mock OrderMapper orderMapper;
    @Mock SseEmitterService sseEmitterService;
    @Mock jakarta.persistence.EntityManager entityManager;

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

    // ── lockMasterOrder / markPaid / cancelUnpaid ────────────────────────────

    @Test
    void lockMasterOrder_returns_the_row_locked_for_update() {
        when(orderRepository.findByIdForUpdate(masterOrder.getId())).thenReturn(Optional.of(masterOrder));

        assertSame(masterOrder, orderService.lockMasterOrder(masterOrder.getId()));
    }

    @Test
    void lockMasterOrder_re_reads_the_row_so_a_cached_entity_is_never_stale() {
        when(orderRepository.findByIdForUpdate(masterOrder.getId())).thenReturn(Optional.of(masterOrder));

        orderService.lockMasterOrder(masterOrder.getId());

        verify(entityManager).refresh(masterOrder, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    void lockMasterOrder_treats_a_sub_order_id_as_not_found() {
        when(orderRepository.findByIdForUpdate(subOrder1.getId())).thenReturn(Optional.of(subOrder1));

        BaseException ex = assertThrows(BaseException.class, () -> orderService.lockMasterOrder(subOrder1.getId()));

        assertEquals(MessageType.ORDER_NOT_FOUND, ex.getMessageType());
    }

    @Test
    void markPaid_skips_a_cancelled_sub_order_and_pays_the_others() {
        masterOrder.setGrandTotal(BigDecimal.TEN);
        OrderTestStates.withStatus(subOrder1, OrderStatus.CANCELLED);

        orderService.markPaid(masterOrder);

        assertEquals(OrderStatus.CANCELLED, subOrder1.getStatus());
        assertEquals(OrderStatus.PAID, subOrder2.getStatus());
        verify(couponReservation).confirm(masterOrder.getId());
    }

    @Test
    void lockMasterOrder_throws_ORDER_NOT_FOUND_for_an_unknown_id() {
        when(orderRepository.findByIdForUpdate(5L)).thenReturn(Optional.empty());

        BaseException ex = assertThrows(BaseException.class, () -> orderService.lockMasterOrder(5L));
        assertEquals(MessageType.ORDER_NOT_FOUND, ex.getMessageType());
    }

    @Test
    void markPaid_marks_every_sub_order_and_the_master_paid_and_confirms_the_coupon() {
        masterOrder.setGrandTotal(BigDecimal.TEN);
        OrderTestStates.withStatus(subOrder1, OrderStatus.PENDING);

        orderService.markPaid(masterOrder);

        assertEquals(OrderStatus.PAID, subOrder1.getStatus());
        assertEquals(OrderStatus.PAID, subOrder2.getStatus());
        assertEquals(OrderStatus.PAID, masterOrder.getStatus());
        verify(couponReservation).confirm(masterOrder.getId());
    }

    @Test
    void markPaid_mails_each_store_once_and_the_buyer_once() {
        masterOrder.setGrandTotal(BigDecimal.TEN);
        OrderTestStates.withStatus(subOrder1, OrderStatus.PENDING);
        sellerOfSubOrders().setEmail("seller@test.com");
        Product product = new Product();
        product.setName("Mouse");
        subOrder1.getOrderItems().add(orderItem(product, 2));

        orderService.markPaid(masterOrder);

        verify(emailService, times(2)).sendNewOrderNotificationToStore(eq("seller@test.com"),
                eq("100"), anyList(), any());
        ArgumentCaptor<List<com.vendora.notification.OrderMailItem>> items = ArgumentCaptor.forClass(List.class);
        verify(emailService, times(1)).sendOrderConfirmationEmail(eq("buyer@test.com"), eq("100"),
                eq(BigDecimal.TEN), items.capture(), any());
        assertEquals(1, items.getValue().size());
        assertEquals("Mouse", items.getValue().get(0).productName());
    }

    @Test
    void markPaid_marks_a_master_without_sub_orders_paid_itself() {
        masterOrder.getSubOrders().clear();
        masterOrder.setGrandTotal(BigDecimal.TEN);

        orderService.markPaid(masterOrder);

        assertEquals(OrderStatus.PAID, masterOrder.getStatus());
        verify(couponReservation).confirm(masterOrder.getId());
        verify(emailService).sendOrderConfirmationEmail(eq("buyer@test.com"), eq("100"), eq(BigDecimal.TEN), eq(List.of()), any());
        verify(emailService, never()).sendNewOrderNotificationToStore(any(), any(), any(), any());
    }

    @Test
    void cancelUnpaid_cancels_sub_orders_restocks_in_ascending_product_order_and_frees_the_coupon() {
        Product p5 = new Product();
        p5.setId(5L);
        Product p2 = new Product();
        p2.setId(2L);
        subOrder1.getOrderItems().add(orderItem(p5, 3));
        subOrder2.getOrderItems().add(orderItem(p2, 1));
        OrderTestStates.withStatus(subOrder1, OrderStatus.PENDING);

        orderService.cancelUnpaid(masterOrder);

        assertEquals(OrderStatus.CANCELLED, masterOrder.getStatus());
        org.mockito.InOrder order = inOrder(productService, couponReservation);
        order.verify(productService).increaseStock(2L, 1);
        order.verify(productService).increaseStock(5L, 3);
        order.verify(couponReservation).release(masterOrder.getId());
        verify(orderRepository).save(masterOrder);
        verifyNoInteractions(emailService);
    }

    @Test
    void cancelUnpaid_cancels_a_master_without_sub_orders_itself() {
        masterOrder.getSubOrders().clear();
        Product p = new Product();
        p.setId(7L);
        masterOrder.setOrderItems(new ArrayList<>(List.of(orderItem(p, 4))));

        orderService.cancelUnpaid(masterOrder);

        assertEquals(OrderStatus.CANCELLED, masterOrder.getStatus());
        verify(productService).increaseStock(7L, 4);
    }

    private OrderItem orderItem(Product product, int quantity) {
        OrderItem item = new OrderItem();
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setPrice(BigDecimal.TEN);
        return item;
    }

    // ── createOrder ──────────────────────────────────────────────────────────

    @Test
    void createOrder_locks_the_cart_row_first_so_a_double_click_cannot_make_two_orders() {
        com.vendora.cart.domain.Cart cart = new com.vendora.cart.domain.Cart();
        cart.setCartItems(new ArrayList<>());
        when(cartService.findEntityCartByUserIdForUpdate(1L)).thenReturn(cart);

        BaseException ex = assertThrows(BaseException.class,
                () -> orderService.createOrder(1L, new com.vendora.order.dto.DtoOrderRequest()));

        assertEquals(MessageType.CART_IS_EMPTY, ex.getMessageType());
        verify(cartService, never()).findEntityCartByUserId(any());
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
