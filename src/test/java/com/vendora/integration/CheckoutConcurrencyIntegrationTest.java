package com.vendora.integration;

import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.cart.ICartService;
import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.catalog.domain.Product;
import com.vendora.checkout.CheckoutFacade;
import com.vendora.coupon.domain.Coupon;
import com.vendora.coupon.domain.CouponType;
import com.vendora.coupon.domain.CouponUsageStatus;
import com.vendora.coupon.internal.CouponRepository;
import com.vendora.coupon.internal.CouponUsageRepository;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.order.IOrderService;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.PaymentRecords;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The master order row and the cart row are locked, so racing requests end in one clean state:
 * one order per cart, and a payment racing the unpaid-order expiry is either fully paid or fully cancelled.
 */
@Timeout(300)
class CheckoutConcurrencyIntegrationTest extends BaseIntegrationTest {

    @Autowired CheckoutFacade checkoutFacade;
    @Autowired ICartService cartService;
    @Autowired CouponRepository couponRepository;
    @Autowired CouponUsageRepository couponUsageRepository;
    @Autowired IOrderService orderService;
    @Autowired PaymentRecords paymentRecords;

    private User seller;
    private Store store;
    private Product product;

    @BeforeEach
    void setUp() {
        seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        store = createStore(seller);
        product = createProduct(store, new BigDecimal("500.00"));
    }

    private Coupon newCoupon() {
        return newCoupon(1);
    }

    private Coupon newCoupon(Integer usageLimit) {
        Coupon coupon = new Coupon();
        coupon.setCode("CC" + uid());
        coupon.setType(CouponType.FIXED_AMOUNT);
        coupon.setDiscountValue(new BigDecimal("50.00"));
        coupon.setStore(store);
        coupon.setUsageLimit(usageLimit);
        return couponRepository.save(coupon);
    }

    private User buyerWithCart(Coupon coupon) {
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        DtoCartItemRequest item = new DtoCartItemRequest();
        item.setProductId(product.getId());
        item.setQuantity(2);
        cartService.addItemToCart(buyer.getId(), item);
        if (coupon != null) {
            cartService.applyCouponToCart(buyer.getId(), coupon.getCode());
        }
        return buyer;
    }

    private DtoOrderRequest requestFor(User buyer) {
        DtoOrderRequest request = new DtoOrderRequest();
        request.setAddressId(createAddress(buyer).getId());
        return request;
    }

    /** A PENDING order with a coupon reservation and a PENDING payment Stripe is never asked about. */
    private Long pendingOrderWithPayment(User buyer) {
        Long orderId = checkoutFacade.placeOrder(buyer.getId(), requestFor(buyer)).getId();
        createPendingPayment(orderRepository.findById(orderId).orElseThrow(), "test_" + uid());
        return orderId;
    }

    private int stock() {
        return productRepository.findById(product.getId()).orElseThrow().getStockQuantity();
    }

    private int usageCount(Coupon coupon) {
        return couponRepository.findById(coupon.getId()).orElseThrow().getUsageCount();
    }

    private Payment paymentOf(Long orderId) {
        return paymentRepository.findByOrderId(orderId).orElseThrow();
    }

    /** Starts all tasks together; one entry per task: null on success, else what it threw. */
    private List<Throwable> runTogether(List<Callable<Object>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CyclicBarrier start = new CyclicBarrier(tasks.size());
        try {
            List<Future<Throwable>> futures = new ArrayList<>();
            for (Callable<Object> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await(30, TimeUnit.SECONDS);
                    try {
                        task.call();
                        return null;
                    } catch (Throwable t) {
                        return t;
                    }
                }));
            }
            List<Throwable> outcomes = new ArrayList<>();
            for (Future<Throwable> f : futures) {
                outcomes.add(f.get(60, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void doubleClickCreatesOneOrder() throws Exception {
        User buyer = buyerWithCart(null);
        DtoOrderRequest request = requestFor(buyer);
        int stockBefore = stock();

        List<Throwable> outcomes = runTogether(List.of(
                () -> checkoutFacade.placeOrder(buyer.getId(), request),
                () -> checkoutFacade.placeOrder(buyer.getId(), request)));

        assertEquals(1, outcomes.stream().filter(t -> t == null).count(), "exactly one request wins: " + outcomes);
        Throwable loser = outcomes.stream().filter(t -> t != null).findFirst().orElseThrow();
        assertInstanceOf(BaseException.class, loser);
        assertEquals(MessageType.CART_IS_EMPTY, ((BaseException) loser).getMessageType());
        assertEquals(1, orderRepository.findByUserIdAndParentOrderIsNullOrderByOrderDateDesc(
                buyer.getId(), Pageable.unpaged()).getTotalElements());
        assertEquals(stockBefore - 2, stock());
    }

    @Test
    void paymentAndExpiryAtSameTime() throws Exception {
        int paid = 0;
        int cancelled = 0;
        for (int round = 0; round < 10; round++) {
            Coupon coupon = newCoupon();
            User buyer = buyerWithCart(coupon);
            int stockBefore = stock();
            Long orderId = pendingOrderWithPayment(buyer);
            assertEquals(stockBefore - 2, stock());

            long headStartForExpiry = round * 4L; // 0..36 ms: the race is hit from both sides
            List<Throwable> outcomes = runTogether(List.of(
                    () -> {
                        Thread.sleep(headStartForExpiry);
                        checkoutFacade.completePayment(orderId, new PaidInfo(null, "pi_" + uid()));
                        return null;
                    },
                    () -> checkoutFacade.expireIfUnpaid(orderId)));

            assertEquals(List.of(), outcomes.stream().filter(t -> t != null).toList(), "round " + round);
            OrderStatus status = orderRepository.findById(orderId).orElseThrow().getStatus();
            if (status == OrderStatus.PAID) {
                paid++;
                assertEquals(PaymentStatus.SUCCESS, paymentOf(orderId).getStatus(), "round " + round);
                assertEquals(CouponUsageStatus.USED,
                        couponUsageRepository.findByOrderId(orderId).orElseThrow().getStatus(), "round " + round);
                assertEquals(1, usageCount(coupon), "round " + round);
                assertEquals(stockBefore - 2, stock(), "round " + round);
            } else {
                cancelled++;
                assertEquals(OrderStatus.CANCELLED, status, "round " + round);
                assertEquals(PaymentStatus.FAILED, paymentOf(orderId).getStatus(), "round " + round);
                assertTrue(couponUsageRepository.findByOrderId(orderId).isEmpty(), "round " + round);
                assertEquals(0, usageCount(coupon), "round " + round);
                assertEquals(stockBefore, stock(), "round " + round);
            }
        }
        System.out.println("[paymentAndExpiryAtSameTime] paid=" + paid + " cancelled=" + cancelled);
    }

    // ── the lock itself ──────────────────────────────────────────────────────

    @Test
    void lockMasterOrderOutsideATransactionFailsFast() {
        User buyer = buyerWithCart(null);
        Long orderId = pendingOrderWithPayment(buyer);

        assertThrows(IllegalTransactionStateException.class, () -> orderService.lockMasterOrder(orderId));
    }

    @Test
    void lockMasterOrderRejectsASubOrderId() {
        User buyer = buyerWithCart(null);
        Long masterId = pendingOrderWithPayment(buyer);
        Long subId = new TransactionTemplate(txManager).execute(
                s -> orderRepository.findById(masterId).orElseThrow().getSubOrders().get(0).getId());

        BaseException ex = assertThrows(BaseException.class,
                () -> new TransactionTemplate(txManager).execute(s -> orderService.lockMasterOrder(subId)));

        assertEquals(MessageType.ORDER_NOT_FOUND, ex.getMessageType());
    }

    @Test
    void lockMasterOrderSeesAStatusCommittedAfterTheOrderWasAlreadyLoaded() {
        User buyer = buyerWithCart(null);
        Long orderId = pendingOrderWithPayment(buyer);

        OrderStatus seen = new TransactionTemplate(txManager).execute(s -> {
            Order cached = em.find(Order.class, orderId); // like Open-Session-in-View: already managed
            assertEquals(OrderStatus.PENDING, cached.getStatus());
            try {
                CompletableFuture.runAsync(() ->
                        checkoutFacade.completePayment(orderId, new PaidInfo("cs_" + uid(), "pi_" + uid())))
                        .get(60, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return orderService.lockMasterOrder(orderId).getStatus();
        });

        assertEquals(OrderStatus.PAID, seen);
    }

    /** Thread 1 holds the master lock for ~300 ms inside its own transaction, then runs {@code whileLocked}. */
    private long[] holdLockThenRunOther(Long orderId, Runnable whileLocked, Callable<Object> other) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch locked = new CountDownLatch(1);
        try {
            Future<?> holder = pool.submit(() -> new TransactionTemplate(txManager).execute(s -> {
                orderService.lockMasterOrder(orderId);
                locked.countDown();
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                whileLocked.run();
                return null;
            }));
            Future<Long> waiter = pool.submit(() -> {
                assertTrue(locked.await(30, TimeUnit.SECONDS));
                long start = System.nanoTime();
                other.call();
                return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            });
            holder.get(60, TimeUnit.SECONDS);
            return new long[]{waiter.get(60, TimeUnit.SECONDS)};
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void expiryHoldingLockMakesPaymentWait() throws Exception {
        Coupon coupon = newCoupon(5);
        User buyer = buyerWithCart(coupon);
        int stockBefore = stock();
        Long orderId = pendingOrderWithPayment(buyer);

        // same two steps as the expiry's cancel: orders cancelled + payment failed, under the lock
        long waitedMs = holdLockThenRunOther(orderId,
                () -> {
                    Order locked = orderService.lockMasterOrder(orderId);
                    orderService.cancelUnpaid(locked, com.vendora.order.CancelReason.BUYER);
                    paymentRecords.markFailed(orderId);
                },
                () -> {
                    checkoutFacade.completePayment(orderId, new PaidInfo("cs_x", "pi_x"));
                    return null;
                })[0];

        assertTrue(waitedMs >= 200, "payment must have waited for the lock, waited only " + waitedMs + " ms");
        assertEquals(OrderStatus.CANCELLED, orderRepository.findById(orderId).orElseThrow().getStatus());
        assertEquals(PaymentStatus.FAILED, paymentOf(orderId).getStatus());
        assertTrue(couponUsageRepository.findByOrderId(orderId).isEmpty());
        assertEquals(0, usageCount(coupon));
        assertEquals(stockBefore, stock());
    }

    @Test
    void paymentHoldingLockMakesExpiryWait() throws Exception {
        Coupon coupon = newCoupon(5);
        User buyer = buyerWithCart(coupon);
        int stockBefore = stock();
        Long orderId = pendingOrderWithPayment(buyer);
        boolean[] expired = new boolean[1];

        long waitedMs = holdLockThenRunOther(orderId,
                () -> checkoutFacade.completePayment(orderId, new PaidInfo("cs_x", "pi_x")),
                () -> {
                    expired[0] = checkoutFacade.expireIfUnpaid(orderId);
                    return null;
                })[0];

        assertTrue(waitedMs >= 200, "expiry must have waited for the lock, waited only " + waitedMs + " ms");
        assertFalse(expired[0]);
        assertEquals(OrderStatus.PAID, orderRepository.findById(orderId).orElseThrow().getStatus());
        assertEquals(PaymentStatus.SUCCESS, paymentOf(orderId).getStatus());
        assertEquals(CouponUsageStatus.USED, couponUsageRepository.findByOrderId(orderId).orElseThrow().getStatus());
        assertEquals(1, usageCount(coupon));
        assertEquals(stockBefore - 2, stock());
    }

    // ── coupon counter ───────────────────────────────────────────────────────

    @Test
    void twoOrdersWithTheSameCouponPaidAtOnceCountTwoUses() throws Exception {
        for (int round = 0; round < 5; round++) {
            Coupon coupon = newCoupon(10);
            Long first = pendingOrderWithPayment(buyerWithCart(coupon));
            Long second = pendingOrderWithPayment(buyerWithCart(coupon));

            List<Throwable> outcomes = runTogether(List.of(
                    () -> { checkoutFacade.completePayment(first, new PaidInfo("cs_a", "pi_a")); return null; },
                    () -> { checkoutFacade.completePayment(second, new PaidInfo("cs_b", "pi_b")); return null; }));

            assertEquals(List.of(), outcomes.stream().filter(t -> t != null).toList(), "round " + round);
            assertEquals(2, usageCount(coupon), "round " + round);
            assertEquals(CouponUsageStatus.USED, couponUsageRepository.findByOrderId(first).orElseThrow().getStatus());
            assertEquals(CouponUsageStatus.USED, couponUsageRepository.findByOrderId(second).orElseThrow().getStatus());
        }
    }

    @Test
    void completePaymentTwiceConfirmsCouponOnce() {
        Coupon coupon = newCoupon();
        User buyer = buyerWithCart(coupon);
        Long orderId = pendingOrderWithPayment(buyer);

        checkoutFacade.completePayment(orderId, new PaidInfo("cs_1", "pi_1"));
        checkoutFacade.completePayment(orderId, new PaidInfo("cs_1", "pi_1"));

        assertCouponConfirmedAndMailedOnce(coupon, buyer, orderId);
    }

    @Test
    void completePaymentRacingItselfConfirmsCouponOnce() throws Exception {
        Coupon coupon = newCoupon();
        User buyer = buyerWithCart(coupon);
        Long orderId = pendingOrderWithPayment(buyer);

        List<Throwable> outcomes = runTogether(List.of(
                () -> { checkoutFacade.completePayment(orderId, new PaidInfo("cs_1", "pi_1")); return null; },
                () -> { checkoutFacade.completePayment(orderId, new PaidInfo("cs_1", "pi_1")); return null; }));

        assertEquals(List.of(), outcomes.stream().filter(t -> t != null).toList());
        assertCouponConfirmedAndMailedOnce(coupon, buyer, orderId);
    }

    private void assertCouponConfirmedAndMailedOnce(Coupon coupon, User buyer, Long orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.PAID, order.getStatus());
        assertEquals(PaymentStatus.SUCCESS, paymentOf(orderId).getStatus());
        assertEquals(CouponUsageStatus.USED, couponUsageRepository.findByOrderId(orderId).orElseThrow().getStatus());
        assertEquals(1, usageCount(coupon));
        verify(mailTransport, after(500).times(1)).send(argThat(m -> m.to().equals(buyer.getEmail())
                && m.key().contains(":order-confirmation:")));
        verify(mailTransport, timeout(5000).times(1)).send(argThat(m -> m.to().equals(seller.getEmail())
                && m.subject().contains("#" + orderId + " ")));
    }
}
