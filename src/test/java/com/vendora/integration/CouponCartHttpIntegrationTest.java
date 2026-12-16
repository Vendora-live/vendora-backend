package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.catalog.domain.Product;
import com.vendora.coupon.domain.Coupon;
import com.vendora.coupon.domain.CouponType;
import com.vendora.coupon.domain.CouponUsage;
import com.vendora.coupon.domain.CouponUsageStatus;
import com.vendora.coupon.internal.CouponRepository;
import com.vendora.coupon.internal.CouponUsageRepository;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins POST /api/coupons/apply and DELETE /api/coupons/remove over HTTP: response JSON, cart row,
 * cart cache, error keys, and how the totals follow later cart changes.
 */
class CouponCartHttpIntegrationTest extends BaseIntegrationTest {

    @Autowired CouponRepository couponRepository;
    @Autowired CouponUsageRepository couponUsageRepository;
    @Autowired StringRedisTemplate redis;
    @Autowired ObjectMapper mapper;

    private Store store;
    private Product product;   // 100.00 each, store
    private User buyer;
    private String token;

    @BeforeEach
    void setUp() {
        store = createStore(createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE));
        product = createProduct(store, new BigDecimal("100.00"));
        buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        token = tokenFor(buyer);
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Coupon coupon(CouponType type, String value, String minOrder) {
        Coupon c = new Coupon();
        c.setCode("CPN" + uid().toUpperCase());
        c.setType(type);
        c.setDiscountValue(new BigDecimal(value));
        c.setMinOrderAmount(new BigDecimal(minOrder));
        c.setStore(store);
        return couponRepository.save(c);
    }

    private HttpHeaders json() {
        HttpHeaders headers = bearerHeaders(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private ResponseEntity<JsonNode> addItem(Product p, int quantity) {
        DtoCartItemRequest req = new DtoCartItemRequest();
        req.setProductId(p.getId());
        req.setQuantity(quantity);
        return restTemplate.exchange("/api/carts/add-item", HttpMethod.POST,
                new HttpEntity<>(req, json()), JsonNode.class);
    }

    private ResponseEntity<JsonNode> apply(String code) {
        return restTemplate.exchange("/api/coupons/apply", HttpMethod.POST,
                new HttpEntity<>(Map.of("code", code), json()), JsonNode.class);
    }

    private ResponseEntity<JsonNode> remove() {
        return restTemplate.exchange("/api/coupons/remove", HttpMethod.DELETE,
                new HttpEntity<>(json()), JsonNode.class);
    }

    private Cart cartRow() {
        return cartRepository.findByUserId(buyer.getId()).orElseThrow();
    }

    private JsonNode cachedCart() throws Exception {
        String cached = redis.opsForValue().get("cart:user:" + buyer.getId());
        assertNotNull(cached, "cart cache entry expected");
        return mapper.readTree(cached);
    }

    private static void assertMoney(String expected, JsonNode actual) {
        assertTrue(actual.isNumber(), "not a number: " + actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual.decimalValue()),
                "expected " + expected + " but was " + actual);
    }

    private static void assertCart(String total, String coupon, String discount, String finalTotal, JsonNode cart) {
        assertMoney(total, cart.path("totalPrice"));
        if (coupon == null) assertTrue(cart.path("appliedCouponCode").isNull());
        else assertEquals(coupon, cart.path("appliedCouponCode").asText());
        assertMoney(discount, cart.path("discountAmount"));
        assertMoney(finalTotal, cart.path("finalTotal"));
    }

    private void assertError(String errorKey, ResponseEntity<JsonNode> response) {
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(errorKey, response.getBody().at("/exception/errorKey").asText());
    }

    // ── apply: success ────────────────────────────────────────────────────────

    @Test
    void apply_fixed_coupon_returns_cart_updates_row_and_cache() throws Exception {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "30.00", "0");
        addItem(product, 2);
        redis.delete("cart:user:" + buyer.getId());

        ResponseEntity<JsonNode> response = apply(c.getCode());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        JsonNode payload = response.getBody().path("payload");
        assertCart("200.00", c.getCode(), "30.00", "170.00", payload);
        assertEquals(buyer.getId(), payload.path("userId").asLong());
        assertEquals(2, payload.path("totalItems").asInt());
        assertEquals(1, payload.path("items").size());

        Cart row = cartRow();
        assertEquals(c.getCode(), row.getAppliedCouponCode());
        assertEquals(0, new BigDecimal("30.00").compareTo(row.getDiscountAmount()));
        assertEquals(0, new BigDecimal("200.00").compareTo(row.getTotalPrice()));

        assertEquals(payload, cachedCart());
    }

    @Test
    void apply_percentage_coupon_discounts_only_items_of_the_coupons_store() {
        Store other = createStore(createActiveUser(uid() + "@seller2.com", "pass", RoleType.CORPORATE));
        Product otherProduct = createProduct(other, new BigDecimal("1000.00"));
        Coupon c = coupon(CouponType.PERCENTAGE, "10", "0");
        addItem(product, 3);
        addItem(otherProduct, 1);

        JsonNode payload = apply(c.getCode()).getBody().path("payload");

        assertCart("1300.00", c.getCode(), "30.00", "1270.00", payload);
    }

    @Test
    void apply_is_case_insensitive_and_stores_the_canonical_code() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "0");
        addItem(product, 1);

        ResponseEntity<JsonNode> response = apply(c.getCode().toLowerCase());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(c.getCode(), response.getBody().at("/payload/appliedCouponCode").asText());
        assertEquals(c.getCode(), cartRow().getAppliedCouponCode());
    }

    @Test
    void fixed_discount_is_capped_at_the_store_subtotal() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "500.00", "0");
        addItem(product, 1);

        assertCart("100.00", c.getCode(), "100.00", "0.00", apply(c.getCode()).getBody().path("payload"));
    }

    @Test
    void apply_with_empty_cart_and_no_minimum_applies_a_zero_discount() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "30.00", "0");

        ResponseEntity<JsonNode> response = apply(c.getCode());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertCart("0", c.getCode(), "0.00", "0", response.getBody().path("payload"));
        assertEquals(c.getCode(), cartRow().getAppliedCouponCode());
    }

    @Test
    void applying_a_second_coupon_replaces_the_first() {
        Coupon first = coupon(CouponType.FIXED_AMOUNT, "10.00", "0");
        Coupon second = coupon(CouponType.PERCENTAGE, "50", "0");
        addItem(product, 2);
        apply(first.getCode());

        JsonNode payload = apply(second.getCode()).getBody().path("payload");

        assertCart("200.00", second.getCode(), "100.00", "100.00", payload);
        assertEquals(second.getCode(), cartRow().getAppliedCouponCode());
    }

    // ── apply: errors (cart row and cache stay as they were) ──────────────────

    private void assertCartUntouched() throws Exception {
        Cart row = cartRow();
        assertNull(row.getAppliedCouponCode());
        assertEquals(0, BigDecimal.ZERO.compareTo(row.getDiscountAmount()));
        assertNull(cachedCart().path("appliedCouponCode").textValue());
    }

    @Test
    void unknown_code_is_rejected() throws Exception {
        addItem(product, 1);

        assertError("COUPON_NOT_FOUND", apply("NOPE" + uid()));
        assertCartUntouched();
    }

    @Test
    void inactive_coupon_is_rejected() throws Exception {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "0");
        c.setActive(false);
        couponRepository.save(c);
        addItem(product, 1);

        assertError("COUPON_INACTIVE", apply(c.getCode()));
        assertCartUntouched();
    }

    @Test
    void expired_coupon_is_rejected() throws Exception {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "0");
        c.setExpiryDate(LocalDateTime.now().minusDays(1));
        couponRepository.save(c);
        addItem(product, 1);

        assertError("COUPON_EXPIRED", apply(c.getCode()));
        assertCartUntouched();
    }

    @Test
    void coupon_at_its_usage_limit_is_rejected() throws Exception {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "0");
        c.setUsageLimit(1);
        c.setUsageCount(1);
        couponRepository.save(c);
        addItem(product, 1);

        assertError("COUPON_USAGE_LIMIT_REACHED", apply(c.getCode()));
        assertCartUntouched();
    }

    @Test
    void coupon_the_buyer_already_used_is_rejected() throws Exception {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "0");
        CouponUsage usage = new CouponUsage();
        usage.setCoupon(c);
        usage.setUser(buyer);
        usage.setOrderId(1L);
        usage.setStatus(CouponUsageStatus.USED);
        couponUsageRepository.save(usage);
        addItem(product, 1);

        assertError("COUPON_ALREADY_USED", apply(c.getCode()));
        assertCartUntouched();
    }

    @Test
    void store_subtotal_below_the_minimum_is_rejected() throws Exception {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "150.00");
        addItem(product, 1);

        assertError("COUPON_MIN_ORDER_NOT_MET", apply(c.getCode()));
        assertCartUntouched();
    }

    @Test
    void emptied_cart_with_a_minimum_is_rejected() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "1.00");
        addItem(product, 1);
        restTemplate.exchange("/api/carts/clear", HttpMethod.DELETE, new HttpEntity<>(json()), JsonNode.class);

        assertError("COUPON_MIN_ORDER_NOT_MET", apply(c.getCode()));
        assertNull(cartRow().getAppliedCouponCode());
    }

    @Test
    void cart_without_an_item_of_the_coupons_store_is_rejected_when_a_minimum_applies() throws Exception {
        Store other = createStore(createActiveUser(uid() + "@seller2.com", "pass", RoleType.CORPORATE));
        Product otherProduct = createProduct(other, new BigDecimal("1000.00"));
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "10.00", "1.00");
        addItem(otherProduct, 1);

        assertError("COUPON_MIN_ORDER_NOT_MET", apply(c.getCode()));
        assertCartUntouched();
    }

    @Test
    void blank_code_is_a_validation_error() {
        ResponseEntity<JsonNode> response = apply("");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("VALIDATION_ERROR", response.getBody().at("/exception/errorKey").asText());
    }

    @Test
    void corporate_user_may_not_apply_coupons() {
        User seller = createActiveUser(uid() + "@s.com", "pass", RoleType.CORPORATE);
        HttpHeaders headers = bearerHeaders(tokenFor(seller));
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> response = restTemplate.exchange("/api/coupons/apply", HttpMethod.POST,
                new HttpEntity<>(Map.of("code", "X"), headers), String.class);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    // ── remove ────────────────────────────────────────────────────────────────

    @Test
    void remove_clears_coupon_in_response_row_and_cache() throws Exception {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "30.00", "0");
        addItem(product, 2);
        apply(c.getCode());

        ResponseEntity<JsonNode> response = remove();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        JsonNode payload = response.getBody().path("payload");
        assertCart("200.00", null, "0", "200.00", payload);

        Cart row = cartRow();
        assertNull(row.getAppliedCouponCode());
        assertEquals(0, BigDecimal.ZERO.compareTo(row.getDiscountAmount()));
        assertEquals(payload, cachedCart());
    }

    @Test
    void remove_without_an_applied_coupon_still_answers_with_the_cart() {
        addItem(product, 1);

        ResponseEntity<JsonNode> response = remove();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertCart("100.00", null, "0", "100.00", response.getBody().path("payload"));
    }

    @Test
    void remove_is_restricted_to_individual_users() {
        User seller = createActiveUser(uid() + "@s.com", "pass", RoleType.CORPORATE);

        ResponseEntity<String> response = restTemplate.exchange("/api/coupons/remove", HttpMethod.DELETE,
                new HttpEntity<>(bearerHeaders(tokenFor(seller))), String.class);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    // ── totals follow later cart changes ──────────────────────────────────────

    @Test
    void percentage_discount_follows_added_items() {
        Coupon c = coupon(CouponType.PERCENTAGE, "10", "0");
        addItem(product, 1);
        apply(c.getCode());

        JsonNode payload = addItem(product, 2).getBody().path("payload");

        assertCart("300.00", c.getCode(), "30.00", "270.00", payload);
        assertEquals(0, new BigDecimal("30.00").compareTo(cartRow().getDiscountAmount()));
    }

    @Test
    void discount_is_recalculated_when_an_item_is_removed() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "150.00", "0");
        JsonNode added = addItem(product, 3).getBody().path("payload");
        long itemId = added.path("items").get(0).path("id").asLong();
        assertCart("300.00", null, "0", "300.00", added);
        apply(c.getCode());

        JsonNode afterQuantity = restTemplate.exchange("/api/carts/items/" + itemId + "/quantity/1",
                HttpMethod.PUT, new HttpEntity<>(json()), JsonNode.class).getBody().path("payload");
        assertCart("100.00", c.getCode(), "100.00", "0.00", afterQuantity);

        JsonNode afterRemove = restTemplate.exchange("/api/carts/items/" + itemId,
                HttpMethod.DELETE, new HttpEntity<>(json()), JsonNode.class).getBody().path("payload");
        assertCart("0", c.getCode(), "0.00", "0", afterRemove);
        assertEquals(c.getCode(), cartRow().getAppliedCouponCode());
    }

    @Test
    void deactivated_coupon_is_dropped_from_the_cart_on_the_next_change() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "30.00", "0");
        addItem(product, 1);
        apply(c.getCode());
        c.setActive(false);
        couponRepository.save(c);

        JsonNode payload = addItem(product, 1).getBody().path("payload");

        assertCart("200.00", null, "0", "200.00", payload);
        assertNull(cartRow().getAppliedCouponCode());
    }

    @Test
    void expired_coupon_is_dropped_from_the_cart_on_the_next_change() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "30.00", "0");
        addItem(product, 1);
        apply(c.getCode());
        c.setExpiryDate(LocalDateTime.now().minusMinutes(1));
        couponRepository.save(c);

        JsonNode payload = addItem(product, 1).getBody().path("payload");

        assertCart("200.00", null, "0", "200.00", payload);
    }

    @Test
    void deleted_coupon_is_dropped_from_the_cart_on_the_next_change() {
        Coupon c = coupon(CouponType.FIXED_AMOUNT, "30.00", "0");
        addItem(product, 1);
        apply(c.getCode());
        couponRepository.delete(c);

        JsonNode payload = addItem(product, 1).getBody().path("payload");

        assertCart("200.00", null, "0", "200.00", payload);
        assertNull(cartRow().getAppliedCouponCode());
    }
}
