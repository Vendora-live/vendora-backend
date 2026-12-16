package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.order.domain.Order;
import com.vendora.review.domain.Review;
import com.vendora.shipping.domain.Shipment;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.RoleType;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.review.internal.ReviewRepository;
import com.vendora.shipping.internal.ShipmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PublicEndpointsIntegrationTest extends BaseIntegrationTest {

    private static final String PAGE = "?pageNumber=0&pageSize=10";

    @Autowired ReviewRepository reviewRepository;
    @Autowired ShipmentRepository shipmentRepository;

    private ResponseEntity<JsonNode> get(String url, User asUser) {
        HttpEntity<Void> http = new HttpEntity<>(asUser == null ? new HttpHeaders() : bearerHeaders(tokenFor(asUser)));
        return restTemplate.exchange(url, HttpMethod.GET, http, JsonNode.class);
    }

    private Review createReview(User user, Product product) {
        Review review = new Review();
        review.setUser(user);
        review.setProduct(product);
        review.setStarRating(5);
        review.setCommentText("great");
        return reviewRepository.save(review);
    }

    // ── 3. public, slim tracking ──────────────────────────────────────────────

    private record ShipmentScenario(User buyer, User seller, Order sub, Shipment shipment) {}

    private ShipmentScenario shipmentScenario() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);
        Order master = createOrder(buyer, address, null, OrderStatus.PAID);
        Order sub = createOrder(buyer, address, master, OrderStatus.SHIPPED);
        sub.setStore(store);
        sub = orderRepository.save(sub);

        Shipment shipment = new Shipment();
        shipment.setOrder(sub);
        shipment.setTrackingNumber("FRK-" + uid().substring(0, 8).toUpperCase());
        shipment.setWarehouse("Istanbul WH");
        shipment.setMode("UPS");
        shipment.setStatus(ShipmentStatus.IN_TRANSIT);
        shipment.setEstimatedDeliveryDate(LocalDateTime.now().plusDays(3));
        shipment = shipmentRepository.save(shipment);
        return new ShipmentScenario(buyer, seller, sub, shipment);
    }

    @Test
    void guest_can_track_shipment_and_response_has_no_address_or_order_id() {
        ShipmentScenario s = shipmentScenario();

        ResponseEntity<JsonNode> response = get("/api/shipments/track/" + s.shipment().getTrackingNumber(), null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        JsonNode payload = response.getBody().path("payload");
        assertEquals(s.shipment().getTrackingNumber(), payload.path("trackingNumber").asText());
        assertEquals("IN_TRANSIT", payload.path("status").asText());
        assertEquals("UPS", payload.path("mode").asText());
        assertEquals("Istanbul WH", payload.path("warehouse").asText());
        assertFalse(payload.path("estimatedDeliveryDate").isMissingNode());
        assertTrue(payload.path("deliveryAddress").isMissingNode(), "deliveryAddress must not be exposed");
        assertTrue(payload.path("orderId").isMissingNode(), "orderId must not be exposed");
    }

    @Test
    void shipment_by_order_id_still_returns_full_dto_for_buyer_and_rejects_guest() {
        ShipmentScenario s = shipmentScenario();

        ResponseEntity<JsonNode> asBuyer = get("/api/shipments/order/" + s.sub().getId(), s.buyer());
        assertEquals(HttpStatus.OK, asBuyer.getStatusCode());
        assertEquals("Test Street 1", asBuyer.getBody().path("payload").path("deliveryAddress").asText());
        assertEquals(s.sub().getId(), asBuyer.getBody().path("payload").path("orderId").asLong());

        assertEquals(HttpStatus.UNAUTHORIZED, get("/api/shipments/order/" + s.sub().getId(), null).getStatusCode());
    }

    // ── 4. @PathVariable binding on review by id / admin delete ───────────────

    @Test
    void admin_can_find_review_by_id() {
        User admin = createActiveUser(uid() + "@admin.com", "pass", RoleType.ADMIN);
        Review review = createReview(createActiveUser(uid() + "@b.com", "pass", RoleType.INDIVIDUAL),
                createProduct(createStore(createActiveUser(uid() + "@s.com", "pass", RoleType.CORPORATE)), BigDecimal.TEN));

        ResponseEntity<JsonNode> response = get("/api/reviews/" + review.getId(), admin);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(review.getId(), response.getBody().path("payload").path("id").asLong());
    }

    @Test
    void admin_can_delete_review_by_id_and_non_admin_cannot() {
        User admin = createActiveUser(uid() + "@admin.com", "pass", RoleType.ADMIN);
        User buyer = createActiveUser(uid() + "@b.com", "pass", RoleType.INDIVIDUAL);
        Review review = createReview(buyer,
                createProduct(createStore(createActiveUser(uid() + "@s.com", "pass", RoleType.CORPORATE)), BigDecimal.TEN));
        String url = "/api/reviews/" + review.getId();

        ResponseEntity<JsonNode> asBuyer = restTemplate.exchange(url, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(buyer))), JsonNode.class);
        assertEquals(HttpStatus.FORBIDDEN, asBuyer.getStatusCode());
        assertTrue(reviewRepository.existsById(review.getId()));

        ResponseEntity<JsonNode> asAdmin = restTemplate.exchange(url, HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(admin))), JsonNode.class);
        assertEquals(HttpStatus.OK, asAdmin.getStatusCode());
        assertFalse(reviewRepository.existsById(review.getId()));
    }

    // ── 5. /{userId}/reviews owner or admin only ──────────────────────────────

    @Test
    void user_reviews_visible_to_owner_and_admin_but_not_to_other_users() {
        User owner = createActiveUser(uid() + "@o.com", "pass", RoleType.INDIVIDUAL);
        User other = createActiveUser(uid() + "@x.com", "pass", RoleType.INDIVIDUAL);
        User admin = createActiveUser(uid() + "@admin.com", "pass", RoleType.ADMIN);
        createReview(owner,
                createProduct(createStore(createActiveUser(uid() + "@s.com", "pass", RoleType.CORPORATE)), BigDecimal.TEN));
        String url = "/api/reviews/" + owner.getId() + "/reviews" + PAGE;

        assertEquals(HttpStatus.OK, get(url, owner).getStatusCode());
        assertEquals(HttpStatus.OK, get(url, admin).getStatusCode());

        ResponseEntity<JsonNode> asOther = get(url, other);
        assertNotEquals(HttpStatus.OK, asOther.getStatusCode());
        assertTrue(asOther.getBody().toString().contains(MessageType_UNAUTHORIZED_TEXT));
    }

    private static final String MessageType_UNAUTHORIZED_TEXT = com.vendora.shared.exception.MessageType.UNAUTHORIZED.getMessage();

    // ── 6. guests can read reviews and stores; writes stay protected ──────────

    @Test
    void guest_can_read_product_reviews_stores_list_and_store_detail() {
        User seller = createActiveUser(uid() + "@s.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        Product product = createProduct(store, BigDecimal.TEN);

        assertEquals(HttpStatus.OK, get("/api/reviews/product/" + product.getId() + PAGE, null).getStatusCode());
        assertEquals(HttpStatus.OK, get("/api/stores" + PAGE, null).getStatusCode());
        ResponseEntity<JsonNode> detail = get("/api/stores/" + store.getId(), null);
        assertEquals(HttpStatus.OK, detail.getStatusCode());
        assertEquals(store.getId(), detail.getBody().path("payload").path("id").asLong());
    }

    @Test
    void guest_writes_to_reviews_and_stores_are_still_rejected() {
        Store store = createStore(createActiveUser(uid() + "@s.com", "pass", RoleType.CORPORATE));
        HttpHeaders json = new HttpHeaders();
        json.setContentType(MediaType.APPLICATION_JSON);

        assertEquals(HttpStatus.UNAUTHORIZED, restTemplate.exchange("/api/reviews", HttpMethod.POST,
                new HttpEntity<>("{\"productId\":1,\"starRating\":5}", json), String.class).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, restTemplate.exchange("/api/stores", HttpMethod.POST,
                new HttpEntity<>("{\"name\":\"x\"}", json), String.class).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, restTemplate.exchange("/api/stores/" + store.getId(), HttpMethod.PUT,
                new HttpEntity<>("{\"name\":\"x\"}", json), String.class).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, restTemplate.exchange("/api/stores/" + store.getId(), HttpMethod.DELETE,
                new HttpEntity<>(json), String.class).getStatusCode());
    }
}
