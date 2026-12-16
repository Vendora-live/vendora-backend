package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A corporate user without a store (or a non-seller) asking for "his" store's data gets the normal
 * UNAUTHORIZED error, not a NullPointerException (500).
 */
class SellerWithoutStoreIntegrationTest extends BaseIntegrationTest {

    private ResponseEntity<JsonNode> get(String url, User caller) {
        return restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(bearerHeaders(tokenFor(caller))), JsonNode.class);
    }

    private void assertUnauthorized(ResponseEntity<JsonNode> response) {
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("UNAUTHORIZED", response.getBody().path("exception").path("errorKey").asText());
    }

    @Test
    void store_orders_of_a_seller_without_store() {
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);

        assertUnauthorized(get("/api/orders/store/1", seller));
    }

    @Test
    void store_refunds_of_a_seller_without_store() {
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);

        assertUnauthorized(get("/api/refunds/store/1", seller));
    }

    @Test
    void store_reviews_of_a_seller_without_store() {
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);

        assertUnauthorized(get("/api/reviews/corporate/1/my-reviews", seller));
    }

    @Test
    void store_reviews_of_a_buyer() {
        User buyer = createActiveUser(uid() + "@buyer.com", "pass1234", RoleType.INDIVIDUAL);

        assertUnauthorized(get("/api/reviews/corporate/1/my-reviews", buyer));
    }
}
