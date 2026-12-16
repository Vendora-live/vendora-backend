package com.vendora.integration;

import com.vendora.account.domain.Address;
import com.vendora.account.domain.CustomerProfile;
import com.vendora.account.domain.RefreshToken;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.catalog.domain.ProductQuestion;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.review.domain.Review;
import com.vendora.shipping.domain.Shipment;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.RoleType;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.account.internal.CustomerProfileRepository;
import com.vendora.catalog.internal.ProductQuestionRepository;
import com.vendora.account.internal.RefreshTokenRepository;
import com.vendora.review.internal.ReviewRepository;
import com.vendora.shipping.internal.ShipmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Characterization tests: what DELETE /api/users/{id} (the only user-deletion path, ADMIN only,
 * UserDeletionServiceImpl.deleteUser) does today, including the parts that look like bugs.
 */
class UserDeletionIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CustomerProfileRepository profileRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ShipmentRepository shipmentRepository;
    @Autowired
    private ProductQuestionRepository questionRepository;

    private ResponseEntity<String> deleteAsAdmin(Long userId) {
        User admin = createActiveUser(uid() + "@test.com", "pass1234", RoleType.ADMIN);
        return restTemplate.exchange("/api/users/" + userId, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(admin))), String.class);
    }

    private int count(String table, String column, Long id) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Integer.class, id);
    }

    private Order individualWithData(Store sellerStore, Product product) {
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.INDIVIDUAL);
        CustomerProfile profile = new CustomerProfile();
        profile.setUser(user);
        profileRepository.save(profile);
        RefreshToken token = new RefreshToken();
        token.setToken("tok-" + uid());
        token.setUser(user);
        token.setExpiresAt(LocalDateTime.now().plusDays(1));
        refreshTokenRepository.save(token);
        Address address = createAddress(user);
        Order master = createOrder(user, address, null, OrderStatus.PAID);
        Order sub = createOrder(user, address, master, OrderStatus.PAID);
        sub.setStore(sellerStore);
        sub = orderRepository.save(sub);
        createOrderItem(sub, product, 1);
        createSuccessfulPayment(master, "cs_" + uid(), "pi_" + uid());
        Shipment shipment = new Shipment();
        shipment.setOrder(sub);
        shipment.setStatus(ShipmentStatus.IN_TRANSIT);
        shipment.setTrackingNumber("TRK-" + uid());
        shipmentRepository.save(shipment);
        Review review = new Review();
        review.setProduct(product);
        review.setUser(user);
        review.setStarRating(5);
        reviewRepository.save(review);
        return master;
    }

    @Test
    void individual_with_data_is_deleted_with_everything_it_owns_and_the_sellers_store_survives() {
        User seller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Store store = createStore(seller);
        Product product = createProduct(store, new BigDecimal("10.00"));
        Order master = individualWithData(store, product);
        Long id = master.getUser().getId();

        ResponseEntity<String> response = deleteAsAdmin(id);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(0, count("users", "id", id));
        assertEquals(0, count("carts", "user_id", id));
        assertEquals(0, count("customer_profiles", "user_id", id));
        assertEquals(0, count("refresh_tokens", "user_id", id));
        assertEquals(0, count("addresses", "user_id", id));
        assertEquals(0, count("orders", "user_id", id));
        assertEquals(0, count("reviews", "user_id", id));
        assertEquals(0, count("payments", "order_id", master.getId()));
        assertEquals(0, count("shipments", "order_id", master.getId()));
        // the other side of the order is untouched
        assertEquals(1, count("users", "id", seller.getId()));
        assertEquals(1, count("stores", "id", store.getId()));
        assertEquals(1, count("products", "id", product.getId()));
    }

    @Test
    void individual_with_refund_request_cannot_be_deleted_and_nothing_is_removed() {
        User seller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Store store = createStore(seller);
        Product product = createProduct(store, new BigDecimal("10.00"));
        Order master = individualWithData(store, product);
        User user = master.getUser();
        Order sub = orderRepository.findAll().stream()
                .filter(o -> o.getParentOrder() != null && o.getParentOrder().getId().equals(master.getId())).findFirst().orElseThrow();
        Long itemId = jdbc.queryForObject("select id from order_items where order_id = ?", Long.class, sub.getId());
        RefundRequest refund = new RefundRequest();
        refund.setUser(user);
        refund.setSubOrder(sub);
        refund.setOrderItem(em.getReference(OrderItem.class, itemId));
        refund.setReason("Damaged");
        refund.setRefundAmount(new BigDecimal("10.00"));
        refundRequestRepository.save(refund);

        ResponseEntity<String> response = deleteAsAdmin(user.getId());

        // the foreign key from refund_requests fails after the earlier deletes: the whole transaction rolls back
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(1, count("users", "id", user.getId()));
        assertEquals(1, count("refund_requests", "user_id", user.getId()));
        assertEquals(1, count("orders", "id", master.getId()));
        assertEquals(1, count("payments", "order_id", master.getId()));
        assertEquals(1, count("addresses", "user_id", user.getId()));
        assertEquals(1, count("reviews", "user_id", user.getId()));
        assertEquals(1, count("refresh_tokens", "user_id", user.getId()));
    }

    @Test
    void individual_with_product_question_cannot_be_deleted() {
        User seller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Product product = createProduct(createStore(seller), new BigDecimal("10.00"));
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.INDIVIDUAL);
        ProductQuestion question = new ProductQuestion();
        question.setProduct(product);
        question.setAskedBy(user);
        question.setQuestionText("Does it fit?");
        questionRepository.save(question);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, deleteAsAdmin(user.getId()).getStatusCode());
        assertEquals(1, count("users", "id", user.getId()));
        assertEquals(1, count("product_questions", "asked_by_user_id", user.getId()));
    }

    @Test
    void corporate_user_with_store_and_no_products_is_deleted_together_with_the_store() {
        User seller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Store store = createStore(seller);

        ResponseEntity<String> response = deleteAsAdmin(seller.getId());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(0, count("users", "id", seller.getId()));
        assertEquals(0, count("stores", "id", store.getId()));
    }

    @Test
    void corporate_user_with_store_and_product_cannot_be_deleted_and_nothing_is_removed() {
        User seller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Store store = createStore(seller);
        Product product = createProduct(store, new BigDecimal("10.00"));

        ResponseEntity<String> response = deleteAsAdmin(seller.getId());

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(1, count("users", "id", seller.getId()));
        assertEquals(1, count("stores", "id", store.getId()));
        assertEquals(1, count("products", "id", product.getId()));
    }

    @Test
    void corporate_user_whose_store_has_received_orders_cannot_be_deleted() {
        User seller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Store store = createStore(seller);
        User buyer = createActiveUser(uid() + "@test.com", "pass1234", RoleType.INDIVIDUAL);
        Order master = createOrder(buyer, createAddress(buyer), null, OrderStatus.PAID);
        Order sub = createOrder(buyer, master.getAddress(), master, OrderStatus.PAID);
        sub.setStore(store);
        orderRepository.save(sub);

        ResponseEntity<String> response = deleteAsAdmin(seller.getId());

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(1, count("users", "id", seller.getId()));
        assertEquals(1, count("stores", "id", store.getId()));
        assertEquals(1, count("orders", "id", sub.getId()));
    }

    @Test
    void corporate_user_without_store_is_deleted() {
        User seller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);

        assertEquals(HttpStatus.OK, deleteAsAdmin(seller.getId()).getStatusCode());
        assertEquals(0, count("users", "id", seller.getId()));
    }

    @Test
    void unknown_user_answers_user_not_found() {
        ResponseEntity<String> response = deleteAsAdmin(999999999L);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertTrue(response.getBody().contains("\"errorKey\":\"USER_NOT_FOUND\""));
    }

    @Test
    void non_admin_cannot_delete_users() {
        User caller = createActiveUser(uid() + "@test.com", "pass1234", RoleType.INDIVIDUAL);
        User victim = createActiveUser(uid() + "@test.com", "pass1234", RoleType.INDIVIDUAL);

        ResponseEntity<String> response = restTemplate.exchange("/api/users/" + victim.getId(), HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(caller))), String.class);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals(1, count("users", "id", victim.getId()));
    }
}
