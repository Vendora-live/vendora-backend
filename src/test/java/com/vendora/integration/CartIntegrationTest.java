package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.catalog.domain.Product;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class CartIntegrationTest extends BaseIntegrationTest {

    // ── helpers ───────────────────────────────────────────────────────────────

    private record CartScenario(User buyer, Product product, String token) {}

    private CartScenario setup() {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        Product product = createProduct(store, new BigDecimal("49.99"));

        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        String token = tokenFor(buyer);
        return new CartScenario(buyer, product, token);
    }

    // ── get cart ──────────────────────────────────────────────────────────────

    @Test
    void get_my_cart_returns_200_with_empty_cart() {
        User user = createActiveUser(uid() + "@test.com", "pass", RoleType.INDIVIDUAL);

        HttpEntity<Void> req = new HttpEntity<>(bearerHeaders(tokenFor(user)));
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/carts/my-cart", HttpMethod.GET, req, String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
    }

    // ── add item ──────────────────────────────────────────────────────────────

    @Test
    void add_item_to_cart_returns_cart_with_one_item() {
        CartScenario s = setup();

        DtoCartItemRequest itemReq = new DtoCartItemRequest();
        itemReq.setProductId(s.product().getId());
        itemReq.setQuantity(2);

        HttpEntity<DtoCartItemRequest> req = new HttpEntity<>(itemReq, bearerHeaders(s.token()));
        ResponseEntity<JsonNode> response = restTemplate.exchange(
                "/api/carts/add-item", HttpMethod.POST, req, JsonNode.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        JsonNode payload = response.getBody().path("payload");
        assertEquals(1, payload.path("items").size());
        assertEquals(2, payload.path("items").get(0).path("quantity").asInt());
    }

    @Test
    void add_same_product_twice_accumulates_quantity() {
        CartScenario s = setup();

        DtoCartItemRequest itemReq = new DtoCartItemRequest();
        itemReq.setProductId(s.product().getId());
        itemReq.setQuantity(2);

        HttpEntity<DtoCartItemRequest> req = new HttpEntity<>(itemReq, bearerHeaders(s.token()));
        restTemplate.exchange("/api/carts/add-item", HttpMethod.POST, req, JsonNode.class);
        ResponseEntity<JsonNode> second = restTemplate.exchange(
                "/api/carts/add-item", HttpMethod.POST, req, JsonNode.class);

        assertEquals(HttpStatus.OK, second.getStatusCode());
        JsonNode payload = second.getBody().path("payload");
        assertEquals(1, payload.path("items").size());
        assertEquals(4, payload.path("items").get(0).path("quantity").asInt());
    }

    // ── update quantity ───────────────────────────────────────────────────────

    @Test
    void update_quantity_to_five_reflects_in_cart() {
        CartScenario s = setup();

        DtoCartItemRequest addReq = new DtoCartItemRequest();
        addReq.setProductId(s.product().getId());
        addReq.setQuantity(1);

        HttpEntity<DtoCartItemRequest> addHttp = new HttpEntity<>(addReq, bearerHeaders(s.token()));
        ResponseEntity<JsonNode> addResponse = restTemplate.exchange(
                "/api/carts/add-item", HttpMethod.POST, addHttp, JsonNode.class);
        long itemId = addResponse.getBody().path("payload").path("items").get(0).path("id").asLong();

        HttpEntity<Void> updateReq = new HttpEntity<>(bearerHeaders(s.token()));
        ResponseEntity<JsonNode> updated = restTemplate.exchange(
                "/api/carts/items/" + itemId + "/quantity/5", HttpMethod.PUT, updateReq, JsonNode.class);

        assertEquals(HttpStatus.OK, updated.getStatusCode());
        assertEquals(5, updated.getBody().path("payload").path("items").get(0).path("quantity").asInt());
    }

    // ── remove item ───────────────────────────────────────────────────────────

    @Test
    void remove_item_empties_cart() {
        CartScenario s = setup();

        DtoCartItemRequest addReq = new DtoCartItemRequest();
        addReq.setProductId(s.product().getId());
        addReq.setQuantity(1);

        HttpEntity<DtoCartItemRequest> addHttp = new HttpEntity<>(addReq, bearerHeaders(s.token()));
        ResponseEntity<JsonNode> addResponse = restTemplate.exchange(
                "/api/carts/add-item", HttpMethod.POST, addHttp, JsonNode.class);
        long itemId = addResponse.getBody().path("payload").path("items").get(0).path("id").asLong();

        HttpEntity<Void> deleteReq = new HttpEntity<>(bearerHeaders(s.token()));
        ResponseEntity<JsonNode> afterDelete = restTemplate.exchange(
                "/api/carts/items/" + itemId, HttpMethod.DELETE, deleteReq, JsonNode.class);

        assertEquals(HttpStatus.OK, afterDelete.getStatusCode());
        assertEquals(0, afterDelete.getBody().path("payload").path("items").size());
    }

    // ── clear cart ────────────────────────────────────────────────────────────

    @Test
    void clear_cart_removes_all_items() {
        CartScenario s = setup();

        DtoCartItemRequest addReq = new DtoCartItemRequest();
        addReq.setProductId(s.product().getId());
        addReq.setQuantity(3);

        HttpEntity<DtoCartItemRequest> addHttp = new HttpEntity<>(addReq, bearerHeaders(s.token()));
        restTemplate.exchange("/api/carts/add-item", HttpMethod.POST, addHttp, JsonNode.class);

        HttpEntity<Void> clearReq = new HttpEntity<>(bearerHeaders(s.token()));
        ResponseEntity<String> clear = restTemplate.exchange(
                "/api/carts/clear", HttpMethod.DELETE, clearReq, String.class);
        assertEquals(HttpStatus.OK, clear.getStatusCode());

        ResponseEntity<JsonNode> cart = restTemplate.exchange(
                "/api/carts/my-cart", HttpMethod.GET, clearReq, JsonNode.class);
        assertEquals(0, cart.getBody().path("payload").path("items").size());
    }
}
