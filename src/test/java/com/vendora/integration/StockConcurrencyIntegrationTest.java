package com.vendora.integration;

import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.catalog.domain.Product;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.cart.ICartService;
import com.vendora.order.IOrderService;
import com.vendora.checkout.CheckoutFacade;
import com.vendora.catalog.IProductService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Stock changes must be atomic in SQL: no overselling, no lost updates, no deadlocks. */
@Timeout(180)
class StockConcurrencyIntegrationTest extends BaseIntegrationTest {

    @Autowired ICartService cartService;
    @Autowired IOrderService orderService;
    @Autowired CheckoutFacade checkoutFacade;
    @Autowired IProductService productService;
    @Autowired JdbcTemplate jdbc;

    private final List<User> users = new ArrayList<>();
    private final List<Store> stores = new ArrayList<>();

    /** Removes everything this class created so other test classes sharing the database are unaffected. */
    @AfterEach
    void cleanUp() {
        if (users.isEmpty()) return;
        String u = ids(users.stream().map(User::getId).toList());
        jdbc.update("DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE user_id IN (" + u + "))");
        jdbc.update("DELETE FROM orders WHERE parent_order_id IS NOT NULL AND user_id IN (" + u + ")");
        jdbc.update("DELETE FROM orders WHERE user_id IN (" + u + ")");
        jdbc.update("DELETE FROM cart_items WHERE cart_id IN (SELECT id FROM carts WHERE user_id IN (" + u + "))");
        jdbc.update("DELETE FROM carts WHERE user_id IN (" + u + ")");
        jdbc.update("DELETE FROM addresses WHERE user_id IN (" + u + ")");
        if (!stores.isEmpty()) {
            jdbc.update("DELETE FROM products WHERE store_id IN (" + ids(stores.stream().map(Store::getId).toList()) + ")");
            jdbc.update("DELETE FROM stores WHERE id IN (" + ids(stores.stream().map(Store::getId).toList()) + ")");
        }
        jdbc.update("DELETE FROM users WHERE id IN (" + u + ")");
    }

    private static String ids(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Product newProduct(int stock) {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        users.add(seller);
        Store store = createStore(seller);
        stores.add(store);
        return productWithStock(store, stock);
    }

    private Product productWithStock(Store store, int stock) {
        Product p = createProduct(store, new BigDecimal("10.00"));
        p.setStockQuantity(stock);
        return productRepository.save(p);
    }

    private User newBuyer() {
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        users.add(buyer);
        return buyer;
    }

    private User buyerWithCart(Product... products) {
        User buyer = newBuyer();
        for (Product p : products) {
            DtoCartItemRequest item = new DtoCartItemRequest();
            item.setProductId(p.getId());
            item.setQuantity(1);
            cartService.addItemToCart(buyer.getId(), item);
        }
        return buyer;
    }

    private Long placeOrder(User buyer) {
        DtoOrderRequest request = new DtoOrderRequest();
        request.setAddressId(createAddress(buyer).getId());
        return orderService.createOrder(buyer.getId(), request).getId();
    }

    private int stock(Product p) {
        return productRepository.findById(p.getId()).orElseThrow().getStockQuantity();
    }

    /** Starts all tasks together; returns one entry per task: null on success, else what it threw. */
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

    private static void assertNoFailures(List<Throwable> outcomes) {
        List<String> failures = outcomes.stream().filter(t -> t != null).map(Throwable::toString).toList();
        assertEquals(List.of(), failures);
    }

    // ── single-call behaviour ─────────────────────────────────────────────────

    @Test
    void reduceStockOfUnknownProductIsProductNotFound() {
        BaseException ex = assertThrows(BaseException.class, () -> productService.reduceStock(Long.MAX_VALUE, 1));
        assertEquals(MessageType.PRODUCT_NOT_FOUND, ex.getMessageType());
    }

    @Test
    void increaseStockOfUnknownProductIsProductNotFound() {
        BaseException ex = assertThrows(BaseException.class, () -> productService.increaseStock(Long.MAX_VALUE, 1));
        assertEquals(MessageType.PRODUCT_NOT_FOUND, ex.getMessageType());
    }

    @Test
    void reduceStockBeyondAvailableIsInsufficientStockNamingTheProduct() {
        Product p = newProduct(2);

        BaseException ex = assertThrows(BaseException.class, () -> productService.reduceStock(p.getId(), 3));

        assertEquals(MessageType.INSUFFICIENT_STOCK, ex.getMessageType());
        assertTrue(ex.getMessage().contains(p.getName()), ex.getMessage());
        assertEquals(2, stock(p));
    }

    // ── concurrency ───────────────────────────────────────────────────────────

    @Test
    void lastItemIsSoldOnce() throws Exception {
        Product p = newProduct(1);
        List<User> buyers = new ArrayList<>();
        for (int i = 0; i < 10; i++) buyers.add(buyerWithCart(p));

        List<Callable<Object>> tasks = buyers.stream().map(b -> (Callable<Object>) () -> placeOrder(b)).toList();
        List<Throwable> outcomes = runTogether(tasks);

        assertEquals(1, outcomes.stream().filter(t -> t == null).count());
        List<Throwable> losers = outcomes.stream().filter(t -> t != null).toList();
        assertEquals(9, losers.size());
        for (Throwable t : losers) {
            assertInstanceOf(BaseException.class, t, t.toString());
            assertEquals(MessageType.INSUFFICIENT_STOCK, ((BaseException) t).getMessageType());
        }
        assertEquals(0, stock(p));
    }

    @Test
    void oppositeCartOrderDoesNotDeadlock() throws Exception {
        Product a = newProduct(1000);
        Product b = newProduct(1000);
        int repeats = 20;

        for (int i = 0; i < repeats; i++) {
            List<User> buyers = List.of(
                    buyerWithCart(a, b), buyerWithCart(b, a), buyerWithCart(a, b), buyerWithCart(b, a));
            assertNoFailures(runTogether(buyers.stream().map(x -> (Callable<Object>) () -> placeOrder(x)).toList()));
        }

        assertEquals(1000 - repeats * 4, stock(a));
        assertEquals(1000 - repeats * 4, stock(b));
    }

    @Test
    void cancelAndOrderAtSameTimeKeepStockCorrect() throws Exception {
        Product a = newProduct(1000);
        Product b = newProduct(1000);
        int repeats = 20;

        for (int i = 0; i < repeats; i++) {
            User first = buyerWithCart(a, b);
            User second = buyerWithCart(b, a);
            Long firstOrder = placeOrder(first);
            Long secondOrder = placeOrder(second);
            User third = buyerWithCart(b, a);
            User fourth = buyerWithCart(a, b);

            List<Callable<Object>> tasks = List.of(
                    () -> { checkoutFacade.cancelByBuyer(firstOrder, first.getId()); return null; },
                    () -> { checkoutFacade.cancelByBuyer(secondOrder, second.getId()); return null; },
                    () -> placeOrder(third),
                    () -> placeOrder(fourth));
            assertNoFailures(runTogether(tasks));

            assertEquals(OrderStatus.CANCELLED, orderRepository.findById(firstOrder).orElseThrow().getStatus());
            assertEquals(OrderStatus.CANCELLED, orderRepository.findById(secondOrder).orElseThrow().getStatus());
        }

        // per repeat: 2 orders placed first, 2 cancelled, 2 new orders placed -> net 2 units each
        assertEquals(1000 - repeats * 2, stock(a));
        assertEquals(1000 - repeats * 2, stock(b));
    }

    @Test
    void renamingProductDoesNotResetStock() {
        Product p = newProduct(10);
        TransactionTemplate outer = new TransactionTemplate(txManager);
        TransactionTemplate sale = new TransactionTemplate(txManager);
        sale.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        outer.executeWithoutResult(status -> {
            // 1. this transaction loads the product (stock 10) and renames it, not flushed yet
            Product loaded = productRepository.findById(p.getId()).orElseThrow();
            loaded.setName("Renamed");
            // 2. a sale commits in its own transaction
            sale.executeWithoutResult(s -> productService.reduceStock(p.getId(), 3));
            // 3. this transaction commits now, flushing the rename
        });

        Product reloaded = productRepository.findById(p.getId()).orElseThrow();
        assertEquals("Renamed", reloaded.getName());
        assertEquals(7, reloaded.getStockQuantity());
    }
}
