package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.catalog.domain.ProductQuestion;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.RoleType;
import com.vendora.order.domain.OrderStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.catalog.internal.ProductQuestionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class StoreSummaryIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private ProductQuestionRepository questionRepository;

    private ResponseEntity<JsonNode> getSummary(Long storeId, String token) {
        HttpEntity<Void> http = new HttpEntity<>(token == null ? new HttpHeaders() : bearerHeaders(token));
        return restTemplate.exchange("/api/stores/" + storeId + "/summary", HttpMethod.GET, http, JsonNode.class);
    }

    private Order sub(User buyer, Address address, Order master, Store store, OrderStatus status,
                      String total, LocalDateTime date) {
        Order o = createOrder(buyer, address, master, status);
        o.setStore(store);
        o.setGrandTotal(new BigDecimal(total));
        o.setOrderDate(date);
        return orderRepository.save(o);
    }

    private Product productWithStock(Store store, int stock) {
        Product p = createProduct(store, new BigDecimal("10.00"));
        p.setStockQuantity(stock);
        return productRepository.save(p);
    }

    private RefundRequest refund(User buyer, Order sub, Product product, RefundRequestStatus status) {
        OrderItem item = createOrderItem(sub, product, 1);
        RefundRequest r = new RefundRequest();
        r.setUser(buyer);
        r.setSubOrder(sub);
        r.setOrderItem(item);
        r.setReason("reason");
        r.setStatus(status);
        r.setRefundAmount(new BigDecimal("10.00"));
        return refundRequestRepository.save(r);
    }

    private void question(User asker, Product product, String answer) {
        ProductQuestion q = new ProductQuestion();
        q.setProduct(product);
        q.setAskedBy(asker);
        q.setQuestionText("Is it good?");
        q.setAnswerText(answer);
        questionRepository.save(q);
    }

    @Test
    void owner_gets_counts_and_today_sales() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        User sellerB = createActiveUser(uid() + "@sellerb.com", "pass", RoleType.CORPORATE);
        Store storeB = createStore(sellerB);
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime today = LocalDate.now().atStartOfDay().plusSeconds(1);
        LocalDateTime yesterday = LocalDate.now().atStartOfDay().minusHours(1);

        Order master = createOrder(buyer, address, null, OrderStatus.PAID);
        Order paid1 = sub(buyer, address, master, store, OrderStatus.PAID, "100.00", today);
        sub(buyer, address, master, store, OrderStatus.PAID, "100.00", today);
        sub(buyer, address, master, store, OrderStatus.SHIPPED, "50.00", today);
        sub(buyer, address, master, store, OrderStatus.CANCELLED, "100.00", today);
        sub(buyer, address, master, store, OrderStatus.PAID, "100.00", yesterday);
        sub(buyer, address, master, store, OrderStatus.PENDING, "100.00", today);
        sub(buyer, address, master, store, OrderStatus.REFUNDED, "100.00", today);
        sub(buyer, address, master, storeB, OrderStatus.PAID, "100.00", now);

        Product p1 = productWithStock(store, 3);
        productWithStock(store, 0);
        productWithStock(store, 20);
        productWithStock(storeB, 1);

        refund(buyer, paid1, p1, RefundRequestStatus.PENDING);
        refund(buyer, paid1, p1, RefundRequestStatus.APPROVED);

        question(buyer, p1, null);
        question(buyer, p1, "Yes");

        ResponseEntity<JsonNode> res = getSummary(store.getId(), tokenFor(seller));

        assertEquals(HttpStatus.OK, res.getStatusCode());
        JsonNode p = res.getBody().path("payload");
        assertEquals(3, p.path("toShip").asLong());
        assertEquals(1, p.path("pendingRefunds").asLong());
        assertEquals(1, p.path("unansweredQuestions").asLong());
        assertEquals(2, p.path("lowStock").asLong());
        assertEquals(0, new BigDecimal("250.00").compareTo(p.path("todaySales").decimalValue()));
    }

    @Test
    void empty_store_returns_zeros() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);

        ResponseEntity<JsonNode> res = getSummary(store.getId(), tokenFor(seller));

        assertEquals(HttpStatus.OK, res.getStatusCode());
        JsonNode p = res.getBody().path("payload");
        assertEquals(0, p.path("toShip").asLong());
        assertEquals(0, p.path("pendingRefunds").asLong());
        assertEquals(0, p.path("unansweredQuestions").asLong());
        assertEquals(0, p.path("lowStock").asLong());
        assertTrue(p.path("todaySales").isNumber());
        assertEquals(0, BigDecimal.ZERO.compareTo(p.path("todaySales").decimalValue()));
    }

    @Test
    void other_corporate_gets_403() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        User other = createActiveUser(uid() + "@other.com", "pass", RoleType.CORPORATE);

        assertEquals(HttpStatus.FORBIDDEN, getSummary(store.getId(), tokenFor(other)).getStatusCode());
    }

    @Test
    void individual_gets_403() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);

        assertEquals(HttpStatus.FORBIDDEN, getSummary(store.getId(), tokenFor(buyer)).getStatusCode());
    }

    @Test
    void no_token_gets_401_or_403() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);

        assertNotEquals(HttpStatus.OK, getSummary(store.getId(), null).getStatusCode());
    }
}
