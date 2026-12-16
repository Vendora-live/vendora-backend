package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.CustomerProfile;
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
import com.vendora.review.domain.Sentiment;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.account.internal.CustomerProfileRepository;
import com.vendora.catalog.internal.ProductQuestionRepository;
import com.vendora.review.internal.ReviewRepository;
import com.vendora.shipping.internal.ShipmentRepository;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Characterization tests: pin the exact JSON the API returns today (field set, null vs absent,
 * types, values) against src/test/resources/contracts/*.json. Only volatile values (ids, timestamps,
 * tokens, random e-mails, sku, tracking numbers, host name) are replaced by placeholders.
 */
class ApiContractIntegrationTest extends BaseIntegrationTest {

    private static final Set<String> TOKEN_FIELDS = Set.of("accessToken", "refreshToken", "twoFactorPendingToken");

    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ProductQuestionRepository questionRepository;
    @Autowired
    private ShipmentRepository shipmentRepository;
    @Autowired
    private CustomerProfileRepository profileRepository;

    // ── helpers ───────────────────────────────────────────────────────────────

    private ResponseEntity<String> get(String url, User asUser) {
        HttpHeaders headers = asUser == null ? new HttpHeaders() : bearerHeaders(tokenFor(asUser));
        return restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private ResponseEntity<String> login(String url, String email, String password) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Real-IP", "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250));
        return restTemplate.exchange(url, HttpMethod.POST,
                new HttpEntity<>(Map.of("email", email, "password", password), headers), String.class);
    }

    private User userWithNames(RoleType role) {
        User user = createActiveUser(uid() + "@test.com", "pass1234", role);
        user.setFirstName("Furkan");
        user.setLastName("Demirci");
        return userRepository.save(user);
    }

    private Store namedStore(User owner, String name) {
        Store store = new Store();
        store.setName(name);
        store.setStatus("ACTIVE");
        store.setOwner(owner);
        return storeRepository.save(store);
    }

    private Product namedProduct(Store store, String name) {
        Product product = createProduct(store, new BigDecimal("50.00"));
        product.setName(name);
        product.setDescription("Contract description");
        return productRepository.save(product);
    }

    /** Replaces volatile values by placeholders that keep the type visible. */
    private void normalize(JsonNode node) {
        if (node instanceof ArrayNode array) {
            array.forEach(this::normalize);
        } else if (node instanceof ObjectNode obj) {
            for (String name : new ArrayList<>(obj.properties().stream().map(Map.Entry::getKey).toList())) {
                JsonNode value = obj.get(name);
                if (value.isContainerNode()) {
                    normalize(value);
                } else if (value.isNumber() && (name.equals("id") || name.endsWith("Id"))) {
                    obj.put(name, "<number>");
                } else if (value.isTextual()) {
                    String text = value.asText();
                    if (text.matches("\\d{4}-\\d{2}-\\d{2}T.*")) obj.put(name, "<datetime>");
                    else if (TOKEN_FIELDS.contains(name)) obj.put(name, "<token>");
                    else if (name.equals("email")) obj.put(name, "<email>");
                    else if (name.equals("sku")) obj.put(name, "<sku>");
                    else if (name.equals("trackingNumber")) obj.put(name, "<tracking>");
                    else if (name.equals("hostName")) obj.put(name, "<host>");
                }
            }
        }
    }

    private void assertContract(String name, JsonNode actual) throws Exception {
        normalize(actual);
        String expected = new String(getClass().getResourceAsStream("/contracts/" + name + ".json").readAllBytes(), StandardCharsets.UTF_8);
        JSONAssert.assertEquals(expected, mapper.writeValueAsString(actual), JSONCompareMode.STRICT);
    }

    private void assertContract(String name, ResponseEntity<String> response) throws Exception {
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertContract(name, mapper.readTree(response.getBody()));
    }

    /** Web login: empty body, cookies carry the session. Names + attributes are pinned, values are not. */
    private void assertWebLoginContract(String name, ResponseEntity<String> response) throws Exception {
        assertEquals(HttpStatus.OK, response.getStatusCode());
        ObjectNode result = mapper.createObjectNode();
        result.set("body", mapper.readTree(response.getBody()));
        ArrayNode cookies = result.putArray("cookies");
        for (String header : response.getHeaders().get(HttpHeaders.SET_COOKIE)) {
            cookies.add(header.replaceFirst("^([^=]+)=[^;]*", "$1=<value>").replaceFirst("Expires=[^;]*", "Expires=<date>"));
            if (header.startsWith("user_meta=")) {
                String json = new String(Base64.getDecoder().decode(header.substring("user_meta=".length(), header.indexOf(';'))), StandardCharsets.UTF_8);
                result.set("userMeta", mapper.readTree(json));
            }
        }
        assertContract(name, result);
    }

    private record Fixture(User buyer, User sellerA, Store storeA, User sellerB, Store storeB,
                           Product productA, Product productB, Order master, Order subA, Order subB,
                           OrderItem itemA, OrderItem itemB) {}

    /** One buyer, one master order, two sub-orders from two stores. */
    private Fixture ordersFixture() {
        User buyer = userWithNames(RoleType.INDIVIDUAL);
        User sellerA = userWithNames(RoleType.CORPORATE);
        User sellerB = userWithNames(RoleType.CORPORATE);
        Store storeA = namedStore(sellerA, "Contract Store A");
        Store storeB = namedStore(sellerB, "Contract Store B");
        Product productA = namedProduct(storeA, "Contract Product A");
        Product productB = namedProduct(storeB, "Contract Product B");
        Address address = createAddress(buyer);
        Order master = createOrder(buyer, address, null, OrderStatus.PARTIALLY_SHIPPED);
        Order subA = createOrder(buyer, address, master, OrderStatus.SHIPPED);
        subA.setStore(storeA);
        subA = orderRepository.save(subA);
        Order subB = createOrder(buyer, address, master, OrderStatus.PAID);
        subB.setStore(storeB);
        subB = orderRepository.save(subB);
        OrderItem itemA = createOrderItem(subA, productA, 2);
        OrderItem itemB = createOrderItem(subB, productB, 1);
        return new Fixture(buyer, sellerA, storeA, sellerB, storeB, productA, productB, master, subA, subB, itemA, itemB);
    }

    // ── login ─────────────────────────────────────────────────────────────────

    @Test
    void web_login_individual() throws Exception {
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.INDIVIDUAL);
        assertWebLoginContract("login-web-individual", login("/api/auth/login", user.getEmail(), "pass1234"));
    }

    @Test
    void web_login_corporate_with_store() throws Exception {
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Store store = namedStore(user, "Contract Store");
        ResponseEntity<String> response = login("/api/auth/login", user.getEmail(), "pass1234");
        String meta = response.getHeaders().get(HttpHeaders.SET_COOKIE).stream().filter(h -> h.startsWith("user_meta=")).findFirst().orElseThrow();
        String json = new String(Base64.getDecoder().decode(meta.substring("user_meta=".length(), meta.indexOf(';'))), StandardCharsets.UTF_8);
        assertEquals(store.getId(), mapper.readTree(json).get("storeId").asLong());
        assertWebLoginContract("login-web-corporate-with-store", response);
    }

    @Test
    void web_login_corporate_without_store() throws Exception {
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        assertWebLoginContract("login-web-corporate-without-store", login("/api/auth/login", user.getEmail(), "pass1234"));
    }

    @Test
    void mobile_login_individual() throws Exception {
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.INDIVIDUAL);
        assertContract("login-mobile-individual", login("/api/auth/mobile/login", user.getEmail(), "pass1234"));
    }

    @Test
    void mobile_login_corporate_with_store() throws Exception {
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        Store store = namedStore(user, "Contract Store");
        ResponseEntity<String> response = login("/api/auth/mobile/login", user.getEmail(), "pass1234");
        assertEquals(store.getId(), mapper.readTree(response.getBody()).at("/payload/storeId").asLong());
        assertContract("login-mobile-corporate-with-store", response);
    }

    @Test
    void mobile_login_corporate_without_store() throws Exception {
        User user = createActiveUser(uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        assertContract("login-mobile-corporate-without-store", login("/api/auth/mobile/login", user.getEmail(), "pass1234"));
    }

    // ── users and profile ─────────────────────────────────────────────────────

    @Test
    void admin_reads_individual_user() throws Exception {
        User admin = createActiveUser(uid() + "@test.com", "pass1234", RoleType.ADMIN);
        User user = userWithNames(RoleType.INDIVIDUAL);
        assertContract("user-individual", get("/api/users/" + user.getId(), admin));
    }

    @Test
    void admin_reads_corporate_user_with_store() throws Exception {
        User admin = createActiveUser(uid() + "@test.com", "pass1234", RoleType.ADMIN);
        User user = userWithNames(RoleType.CORPORATE);
        Store store = namedStore(user, "Contract Store");
        ResponseEntity<String> response = get("/api/users/" + user.getId(), admin);
        assertEquals(store.getId(), mapper.readTree(response.getBody()).at("/payload/storeId").asLong());
        assertContract("user-corporate-with-store", response);
    }

    @Test
    void admin_reads_corporate_user_without_store() throws Exception {
        User admin = createActiveUser(uid() + "@test.com", "pass1234", RoleType.ADMIN);
        User user = userWithNames(RoleType.CORPORATE);
        assertContract("user-corporate-without-store", get("/api/users/" + user.getId(), admin));
    }

    @Test
    void admin_user_search_page() throws Exception {
        User admin = createActiveUser(uid() + "@test.com", "pass1234", RoleType.ADMIN);
        User user = createActiveUser("search-" + uid() + "@test.com", "pass1234", RoleType.CORPORATE);
        namedStore(user, "Contract Store");
        assertContract("user-search-page", get("/api/users/search?email=" + user.getEmail() + "&pageNumber=0&pageSize=10", admin));
    }

    @Test
    void my_profile() throws Exception {
        User user = userWithNames(RoleType.INDIVIDUAL);
        CustomerProfile profile = new CustomerProfile();
        profile.setUser(user);
        profile.setAge(30);
        profile.setCity("Izmir");
        profile.setCountry("Turkey");
        profileRepository.save(profile);
        assertContract("customer-profile", get("/api/customer-profiles/my-profile", user));
    }

    // ── stores and products ───────────────────────────────────────────────────

    @Test
    void store_by_id_and_sellers_own_stores() throws Exception {
        User seller = userWithNames(RoleType.CORPORATE);
        Store store = namedStore(seller, "Contract Store");
        assertContract("store", get("/api/stores/" + store.getId(), null));
        assertContract("store-my-stores", get("/api/stores/my-stores?pageNumber=0&pageSize=10", seller));
    }

    @Test
    void product_single_and_store_list() throws Exception {
        User seller = userWithNames(RoleType.CORPORATE);
        User buyer = userWithNames(RoleType.INDIVIDUAL);
        Store store = namedStore(seller, "Contract Store");
        Product product = namedProduct(store, "Contract Product");
        Review review = new Review();
        review.setProduct(product);
        review.setUser(buyer);
        review.setStarRating(4);
        review.setCommentText("Good");
        review.setSentiment(Sentiment.POSITIVE);
        reviewRepository.save(review);
        assertContract("product", get("/api/products/" + product.getId(), null));
        assertContract("product-store-list", get("/api/products/store/" + store.getId() + "?pageNumber=0&pageSize=10", null));
    }

    // ── orders ────────────────────────────────────────────────────────────────

    @Test
    void orders_as_buyer() throws Exception {
        Fixture f = ordersFixture();
        assertContract("orders-buyer-list", get("/api/orders/my-orders?pageNumber=0&pageSize=10", f.buyer()));
        assertContract("orders-buyer-detail", get("/api/orders/" + f.master().getId(), f.buyer()));
    }

    @Test
    void orders_as_seller() throws Exception {
        Fixture f = ordersFixture();
        assertContract("orders-seller-list", get("/api/orders/store/" + f.storeA().getId() + "?pageNumber=0&pageSize=10", f.sellerA()));
        assertContract("orders-seller-detail", get("/api/orders/" + f.subA().getId(), f.sellerA()));
    }

    // ── refund, shipment, review, question ────────────────────────────────────

    @Test
    void refund_reads() throws Exception {
        Fixture f = ordersFixture();
        RefundRequest refund = new RefundRequest();
        refund.setUser(f.buyer());
        refund.setSubOrder(f.subA());
        refund.setOrderItem(f.itemA());
        refund.setReason("Damaged");
        refund.setRefundAmount(new BigDecimal("50.00"));
        refundRequestRepository.save(refund);
        assertContract("refund-buyer-list", get("/api/refunds/my-requests?pageNumber=0&pageSize=10", f.buyer()));
        assertContract("refund-seller-list", get("/api/refunds/store/" + f.storeA().getId() + "?pageNumber=0&pageSize=10", f.sellerA()));
    }

    @Test
    void shipment_reads() throws Exception {
        Fixture f = ordersFixture();
        Shipment shipment = new Shipment();
        shipment.setOrder(f.subA());
        shipment.setWarehouse("Contract Warehouse");
        shipment.setMode("STANDARD");
        shipment.setStatus(ShipmentStatus.IN_TRANSIT);
        shipment.setTrackingNumber("TRK-" + uid());
        shipment.setEstimatedDeliveryDate(LocalDateTime.now().plusDays(3));
        shipment = shipmentRepository.save(shipment);
        assertContract("shipment-by-order", get("/api/shipments/order/" + f.subA().getId(), f.buyer()));
        assertContract("shipment-seller-list", get("/api/shipments/my-shipments?pageNumber=0&pageSize=10", f.sellerA()));
        assertContract("shipment-track", get("/api/shipments/track/" + shipment.getTrackingNumber(), null));
    }

    @Test
    void review_reads() throws Exception {
        Fixture f = ordersFixture();
        Review review = new Review();
        review.setProduct(f.productA());
        review.setUser(f.buyer());
        review.setStarRating(5);
        review.setCommentText("Great");
        review.setSentiment(Sentiment.POSITIVE);
        review = reviewRepository.save(review);
        assertContract("review-product-list", get("/api/reviews/product/" + f.productA().getId() + "?pageNumber=0&pageSize=10", null));
        assertContract("review-single", get("/api/reviews/" + review.getId(), f.buyer()));
    }

    @Test
    void product_question_reads() throws Exception {
        Fixture f = ordersFixture();
        ProductQuestion answered = new ProductQuestion();
        answered.setProduct(f.productA());
        answered.setAskedBy(f.buyer());
        answered.setQuestionText("Does it fit?");
        answered.setAnswerText("Yes");
        answered.setAnsweredBy(f.sellerA());
        answered.setAnsweredAt(LocalDateTime.now());
        answered.setCreatedAt(LocalDateTime.now().minusMinutes(5));
        questionRepository.save(answered);
        ProductQuestion open = new ProductQuestion();
        open.setProduct(f.productA());
        open.setAskedBy(f.buyer());
        open.setQuestionText("Which colours?");
        open.setCreatedAt(LocalDateTime.now());
        questionRepository.save(open);
        assertContract("question-product-list", get("/api/questions/product/" + f.productA().getId() + "?pageNumber=0&pageSize=10", null));
        assertContract("question-store-list", get("/api/questions/store/" + f.storeA().getId() + "?pageNumber=0&pageSize=10", f.sellerA()));
    }

    // ── error body ────────────────────────────────────────────────────────────

    @Test
    void error_body_for_unknown_order() throws Exception {
        User buyer = userWithNames(RoleType.INDIVIDUAL);
        ResponseEntity<String> response = get("/api/orders/999999999", buyer);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        JsonNode body = mapper.readTree(response.getBody());
        assertEquals("ORDER_NOT_FOUND", body.at("/exception/errorKey").asText());
        assertContract("error-order-not-found", body);
    }
}
