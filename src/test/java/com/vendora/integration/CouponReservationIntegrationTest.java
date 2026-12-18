package com.vendora.integration;

import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.coupon.domain.Coupon;
import com.vendora.order.domain.Order;
import com.vendora.store.domain.Store;
import com.vendora.coupon.domain.CouponType;
import com.vendora.coupon.domain.CouponUsageStatus;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.coupon.internal.CouponRepository;
import com.vendora.coupon.internal.CouponUsageRepository;
import com.vendora.checkout.internal.UnpaidOrderExpiry;
import com.vendora.cart.ICartService;
import com.vendora.order.IOrderService;
import com.vendora.checkout.CheckoutFacade;
import com.vendora.payment.IPaymentService;
import com.stripe.model.PaymentIntent;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.MockedStatic;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * A coupon is only "used" once the order is paid. Until then the order holds a reservation:
 * it counts against the usage limit, and cancelling or never paying gives the coupon back.
 */
class CouponReservationIntegrationTest extends BaseIntegrationTest {

    @Autowired ICartService cartService;
    @Autowired IOrderService orderService;
    @Autowired CheckoutFacade checkoutFacade;
    @Autowired IPaymentService paymentService;
    @Autowired CouponRepository couponRepository;
    @Autowired CouponUsageRepository couponUsageRepository;
    @Autowired UnpaidOrderExpiry unpaidOrderExpiry;

    private Store store;
    private Product product;
    private Coupon coupon;

    @BeforeEach
    void setUp() {
        store = createStore(createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE));
        product = createProduct(store, new BigDecimal("500.00"));
        coupon = new Coupon();
        coupon.setCode("RES" + uid());
        coupon.setType(CouponType.FIXED_AMOUNT);
        coupon.setDiscountValue(new BigDecimal("50.00"));
        coupon.setStore(store);
        coupon.setUsageLimit(1);
        coupon = couponRepository.save(coupon);
    }

    /** Buyer with the product in the cart and the coupon applied. */
    private User buyerWithCouponInCart() {
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(product.getId());
        item.setQuantity(2);
        cartService.addItemToCart(buyer.getId(), item);
        cartService.applyCouponToCart(buyer.getId(), coupon.getCode());
        return buyer;
    }

    private Long placeOrder(User buyer) {
        DtoOrderRequest request = new DtoOrderRequest();
        request.setAddressId(createAddress(buyer).getId());
        return orderService.createOrder(buyer.getId(), request).getId();
    }

    private int usageCount() {
        return couponRepository.findById(coupon.getId()).orElseThrow().getUsageCount();
    }

    private int stock() {
        return productRepository.findById(product.getId()).orElseThrow().getStockQuantity();
    }

    @Test
    void placed_order_reserves_the_coupon_without_counting_a_use() {
        Long orderId = placeOrder(buyerWithCouponInCart());

        assertEquals(CouponUsageStatus.RESERVED,
                couponUsageRepository.findByOrderId(orderId).orElseThrow().getStatus());
        assertEquals(0, usageCount());
    }

    @Test
    void paid_order_turns_the_reservation_into_a_counted_use() {
        Long orderId = placeOrder(buyerWithCouponInCart());
        createPendingPayment(orderRepository.findById(orderId).orElseThrow(), "pi_" + uid());

        paymentService.updatePaymentStatus(orderId, PaymentStatus.SUCCESS, null, "pi_paid");

        assertEquals(CouponUsageStatus.USED,
                couponUsageRepository.findByOrderId(orderId).orElseThrow().getStatus());
        assertEquals(1, usageCount());
    }

    @Test
    void cancelled_order_gives_the_coupon_back() {
        User buyer = buyerWithCouponInCart();
        Long orderId = placeOrder(buyer);

        checkoutFacade.cancelByBuyer(orderId, buyer.getId());

        assertTrue(couponUsageRepository.findByOrderId(orderId).isEmpty());
        assertEquals(0, usageCount());
        assertDoesNotThrow(() -> buyerCanApplyAgain(buyer));
    }

    private void buyerCanApplyAgain(User buyer) {
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(product.getId());
        item.setQuantity(1);
        cartService.addItemToCart(buyer.getId(), item);
        cartService.applyCouponToCart(buyer.getId(), coupon.getCode());
    }

    @Test
    void reservations_count_against_the_usage_limit() {
        placeOrder(buyerWithCouponInCart()); // limit 1, held by a pending order

        BaseException ex = assertThrows(BaseException.class, this::buyerWithCouponInCart);
        assertTrue(ex.getMessage().startsWith(MessageType.COUPON_USAGE_LIMIT_REACHED.getMessage()));
    }

    @Test
    void order_placed_while_the_last_use_got_reserved_is_refused() {
        User first = buyerWithCouponInCart();
        User second = buyerWithCouponInCart(); // both applied while the coupon was free
        placeOrder(first);

        BaseException ex = assertThrows(BaseException.class, () -> placeOrder(second));
        assertTrue(ex.getMessage().startsWith(MessageType.COUPON_USAGE_LIMIT_REACHED.getMessage()));
    }

    @Test
    void unpaid_order_past_the_timeout_is_cancelled_with_stock_and_coupon_back() {
        int stockBefore = stock();
        Long orderId = placeOrder(buyerWithCouponInCart());
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setOrderDate(LocalDateTime.now().minusMinutes(31));
        orderRepository.save(order);

        unpaidOrderExpiry.expireUnpaidOrders();

        assertEquals(OrderStatus.CANCELLED, orderRepository.findById(orderId).orElseThrow().getStatus());
        assertTrue(couponUsageRepository.findByOrderId(orderId).isEmpty());
        assertEquals(stockBefore, stock());
    }

    @Test
    void expired_order_that_stripe_did_charge_is_marked_paid_not_cancelled() {
        Long orderId = placeOrder(buyerWithCouponInCart());
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setOrderDate(LocalDateTime.now().minusMinutes(31));
        orderRepository.save(order);
        String intentId = "pi_late_" + uid();
        createPendingPayment(order, intentId);

        PaymentIntent charged = mock(PaymentIntent.class);
        when(charged.getId()).thenReturn(intentId);
        when(charged.getStatus()).thenReturn("succeeded");
        try (MockedStatic<PaymentIntent> stripe = mockStatic(PaymentIntent.class)) {
            stripe.when(() -> PaymentIntent.retrieve(intentId)).thenReturn(charged);

            unpaidOrderExpiry.expireUnpaidOrders();
        }

        assertEquals(OrderStatus.PAID, orderRepository.findById(orderId).orElseThrow().getStatus());
        assertEquals(CouponUsageStatus.USED,
                couponUsageRepository.findByOrderId(orderId).orElseThrow().getStatus());
        assertEquals(1, usageCount());
    }

    @Test
    void recent_unpaid_order_is_left_alone() {
        Long orderId = placeOrder(buyerWithCouponInCart());

        unpaidOrderExpiry.expireUnpaidOrders();

        assertEquals(OrderStatus.PENDING, orderRepository.findById(orderId).orElseThrow().getStatus());
        assertEquals(CouponUsageStatus.RESERVED,
                couponUsageRepository.findByOrderId(orderId).orElseThrow().getStatus());
    }
}
