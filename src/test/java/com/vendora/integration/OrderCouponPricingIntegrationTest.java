package com.vendora.integration;

import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.cart.ICartService;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.catalog.domain.Product;
import com.vendora.coupon.domain.Coupon;
import com.vendora.coupon.domain.CouponType;
import com.vendora.coupon.domain.CouponUsageStatus;
import com.vendora.coupon.internal.CouponRepository;
import com.vendora.coupon.internal.CouponUsageRepository;
import com.vendora.order.IOrderService;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/** Order totals come from current prices; the coupon is locked and re-checked when the order is placed. */
class OrderCouponPricingIntegrationTest extends BaseIntegrationTest {

    @Autowired ICartService cartService;
    @Autowired IOrderService orderService;
    @Autowired CouponRepository couponRepository;
    @Autowired CouponUsageRepository couponUsageRepository;

    private Store store;
    private Product product;

    @BeforeEach
    void setUp() {
        store = createStore(createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE));
        product = createProduct(store, new BigDecimal("60.00"));
    }

    private Coupon coupon(CouponType type, String value, String minOrder, Integer usageLimit) {
        Coupon c = new Coupon();
        c.setCode("OC" + uid());
        c.setType(type);
        c.setDiscountValue(new BigDecimal(value));
        c.setMinOrderAmount(new BigDecimal(minOrder));
        c.setUsageLimit(usageLimit);
        c.setStore(store);
        return couponRepository.save(c);
    }

    private void addToCart(User buyer, int quantity) {
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(product.getId());
        item.setQuantity(quantity);
        cartService.addItemToCart(buyer.getId(), item);
    }

    private User buyerWithCart(int quantity, Coupon coupon) {
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        addToCart(buyer, quantity);
        if (coupon != null) cartService.applyCouponToCart(buyer.getId(), coupon.getCode());
        return buyer;
    }

    private DtoOrderRequest requestFor(User buyer) {
        DtoOrderRequest request = new DtoOrderRequest();
        request.setAddressId(createAddress(buyer).getId());
        return request;
    }

    private void setPrice(String price) {
        Product p = productRepository.findById(product.getId()).orElseThrow();
        p.setUnitPrice(new BigDecimal(price));
        productRepository.save(p);
    }

    private int stock() {
        return productRepository.findById(product.getId()).orElseThrow().getStockQuantity();
    }

    private long couponUsageRows(Coupon coupon) {
        return couponUsageRepository.countByCouponIdAndStatus(coupon.getId(), CouponUsageStatus.RESERVED);
    }

    private MessageType failureOf(Future<?> future) throws InterruptedException {
        try {
            future.get();
            return null;
        } catch (ExecutionException e) {
            return ((BaseException) e.getCause()).getMessageType();
        }
    }

    @Test
    void orderTotalsUseCurrentPrices() {
        Coupon coupon = coupon(CouponType.FIXED_AMOUNT, "20.00", "0", null);
        User buyer = buyerWithCart(2, coupon); // cart totals stored at 60.00 x 2
        setPrice("75.00");

        Long masterId = orderService.createOrder(buyer.getId(), requestFor(buyer)).getId();

        new TransactionTemplate(txManager).executeWithoutResult(s -> {
            Order master = orderRepository.findById(masterId).orElseThrow();
            assertEquals(1, master.getSubOrders().size());
            Order sub = master.getSubOrders().get(0);
            OrderItem line = sub.getOrderItems().get(0);

            assertEquals(0, new BigDecimal("75.00").compareTo(line.getPrice()));
            assertEquals(0, new BigDecimal("150.00").compareTo(sub.getSubtotal()));
            assertEquals(0, new BigDecimal("20.00").compareTo(sub.getDiscountAmount()));
            assertEquals(0, new BigDecimal("130.00").compareTo(sub.getGrandTotal()));

            BigDecimal lines = line.getPrice().multiply(BigDecimal.valueOf(line.getQuantity()));
            assertEquals(0, lines.subtract(new BigDecimal("20.00")).compareTo(master.getGrandTotal()));
            assertEquals(0, new BigDecimal("150.00").compareTo(master.getSubtotal()));
            assertEquals(0, new BigDecimal("20.00").compareTo(master.getDiscountAmount()));
            assertEquals(0, sub.getGrandTotal().compareTo(master.getGrandTotal()));
        });
    }

    @Test
    void lastCouponSlotIsTakenOnce() throws Exception {
        Coupon coupon = coupon(CouponType.FIXED_AMOUNT, "10.00", "0", 1);
        int buyers = 10;
        List<User> users = new ArrayList<>();
        List<DtoOrderRequest> requests = new ArrayList<>();
        for (int i = 0; i < buyers; i++) {
            User b = buyerWithCart(1, coupon); // all applied while the coupon was still free
            users.add(b);
            requests.add(requestFor(b));
        }

        ExecutorService pool = Executors.newFixedThreadPool(buyers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < buyers; i++) {
            User b = users.get(i);
            DtoOrderRequest r = requests.get(i);
            futures.add(pool.submit(() -> {
                start.await();
                return orderService.createOrder(b.getId(), r);
            }));
        }
        start.countDown();

        int created = 0;
        int limitReached = 0;
        for (Future<?> f : futures) {
            MessageType failure = failureOf(f);
            if (failure == null) created++;
            else if (failure == MessageType.COUPON_USAGE_LIMIT_REACHED) limitReached++;
        }
        pool.shutdownNow();

        assertEquals(1, created);
        assertEquals(buyers - 1, limitReached);
        assertEquals(1, couponUsageRows(coupon));
    }

    @Test
    void sameUserCannotUseCouponInTwoOrders() {
        Coupon coupon = coupon(CouponType.FIXED_AMOUNT, "10.00", "0", null);
        User buyer = buyerWithCart(1, coupon);
        orderService.createOrder(buyer.getId(), requestFor(buyer));

        // a stale second device still carries the code
        addToCart(buyer, 1);
        Cart cart = cartRepository.findByUserId(buyer.getId()).orElseThrow();
        cart.setAppliedCouponCode(coupon.getCode());
        cartRepository.save(cart);

        BaseException ex = assertThrows(BaseException.class,
                () -> orderService.createOrder(buyer.getId(), requestFor(buyer)));
        assertEquals(MessageType.COUPON_ALREADY_USED, ex.getMessageType());
        assertEquals(1, couponUsageRows(coupon));
    }

    @Test
    void couponBelowMinimumAfterPriceChangeIsRejected() {
        Coupon coupon = coupon(CouponType.FIXED_AMOUNT, "10.00", "100.00", null);
        User buyer = buyerWithCart(2, coupon); // 120.00 >= 100.00
        setPrice("40.00");                     // 80.00 now
        int stockBefore = stock();

        BaseException ex = assertThrows(BaseException.class,
                () -> orderService.createOrder(buyer.getId(), requestFor(buyer)));

        assertEquals(MessageType.COUPON_MIN_ORDER_NOT_MET, ex.getMessageType());
        assertTrue(orderRepository.findByUserIdAndParentOrderIsNullOrderByOrderDateDesc(
                buyer.getId(), PageRequest.of(0, 10)).isEmpty());
        assertEquals(stockBefore, stock());
        assertEquals(0, couponUsageRows(coupon));
    }

    @Test
    void couponDiscountIsSpreadOverTheStoreItems() {
        Product second = createProduct(store, new BigDecimal("40.00"));
        Coupon coupon = coupon(CouponType.FIXED_AMOUNT, "10.01", "0", null);
        User buyer = buyerWithCart(1, null);
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(second.getId());
        item.setQuantity(1);
        cartService.addItemToCart(buyer.getId(), item);
        cartService.applyCouponToCart(buyer.getId(), coupon.getCode());

        Long masterId = orderService.createOrder(buyer.getId(), requestFor(buyer)).getId();

        new TransactionTemplate(txManager).executeWithoutResult(s -> {
            Order sub = orderRepository.findById(masterId).orElseThrow().getSubOrders().get(0);
            BigDecimal firstShare = sub.getOrderItems().stream()
                    .filter(i -> i.getProduct().getId().equals(product.getId())).findFirst().orElseThrow().getDiscountAmount();
            BigDecimal secondShare = sub.getOrderItems().stream()
                    .filter(i -> i.getProduct().getId().equals(second.getId())).findFirst().orElseThrow().getDiscountAmount();

            assertEquals(0, new BigDecimal("6.01").compareTo(firstShare)); // 6.006 down + the leftover cent
            assertEquals(0, new BigDecimal("4.00").compareTo(secondShare));
            assertEquals(0, new BigDecimal("10.01").compareTo(sub.getDiscountAmount()));
            assertEquals(0, new BigDecimal("10.01").compareTo(orderRepository.findById(masterId).orElseThrow().getDiscountAmount()));
        });
    }
}
