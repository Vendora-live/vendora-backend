package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.catalog.domain.Product;
import com.vendora.review.domain.Review;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.RoleType;
import com.vendora.review.internal.ReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Product responses carry averageRating (1 decimal) and reviewCount; clients show them under the price. */
class ProductRatingIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private ReviewRepository reviewRepository;

    private Store store;
    private Product rated;
    private Product unrated;

    @BeforeEach
    void seed() {
        store = createStore(createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE));
        rated = createProduct(store, new BigDecimal("10.00"));
        unrated = createProduct(store, new BigDecimal("10.00"));
        review(rated, 5);
        review(rated, 4);
        review(rated, 4);
    }

    private void review(Product product, int stars) {
        Review r = new Review();
        r.setProduct(product);
        r.setUser(createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL));
        r.setStarRating(stars);
        reviewRepository.save(r);
    }

    private JsonNode get(String path) {
        ResponseEntity<JsonNode> response = restTemplate.getForEntity(path, JsonNode.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        return response.getBody().get("payload");
    }

    private JsonNode inPage(JsonNode page, Product product) {
        for (JsonNode n : page.get("content")) {
            if (n.get("id").asLong() == product.getId()) return n;
        }
        return fail("product " + product.getId() + " not in page");
    }

    @Test
    void detail_has_rounded_average_and_count() {
        JsonNode p = get("/api/products/" + rated.getId());
        assertEquals(4.3, p.get("averageRating").asDouble());
        assertEquals(3, p.get("reviewCount").asInt());
    }

    @Test
    void product_without_reviews_has_zero_count_and_null_average() {
        JsonNode p = get("/api/products/" + unrated.getId());
        assertEquals(0, p.get("reviewCount").asInt());
        assertTrue(p.get("averageRating").isNull());
    }

    @Test
    void list_and_store_list_carry_ratings() {
        JsonNode all = get("/api/products?pageNumber=0&pageSize=1000");
        assertEquals(3, inPage(all, rated).get("reviewCount").asInt());
        assertEquals(0, inPage(all, unrated).get("reviewCount").asInt());

        JsonNode byStore = get("/api/products/store/" + store.getId() + "?pageNumber=0&pageSize=100");
        assertEquals(4.3, inPage(byStore, rated).get("averageRating").asDouble());
    }
}
