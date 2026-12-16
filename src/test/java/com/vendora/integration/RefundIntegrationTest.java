package com.vendora.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.stripe.Stripe;
import com.vendora.refund.dto.DtoRefundRequest;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.payment.domain.Payment;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.RoleType;
import com.vendora.order.domain.OrderStatus;
import com.vendora.refund.domain.RefundRequestStatus;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;

import java.time.LocalDateTime;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

class RefundIntegrationTest extends BaseIntegrationTest {

    private static WireMockServer wireMockServer;

    @BeforeAll
    static void startWireMock() {
        wireMockServer = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        wireMockServer.start();
        Stripe.overrideApiBase("http://localhost:" + wireMockServer.port());
    }

    @AfterAll
    static void stopWireMock() {
        if (wireMockServer != null) {
            wireMockServer.stop();
        }
        Stripe.overrideApiBase("https://api.stripe.com");
    }

    // ── test scenario builder ─────────────────────────────────────────────────

    private record RefundScenario(
            User buyer, User seller, Store store, Product product,
            Order master, Order sub, OrderItem item, Payment payment) {}

    private RefundScenario buildDeliveredScenario(LocalDateTime deliveredAt) {
        User seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        Product product = createProduct(store, new java.math.BigDecimal("50.00"));

        User buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);

        Order master = createOrder(buyer, address, null, OrderStatus.PAID);
        Order sub = createDeliveredSubOrder(buyer, address, master, store, deliveredAt);
        OrderItem item = createOrderItem(sub, product, 2);

        Payment payment = createSuccessfulPayment(master, "cs_test_" + uid(), "pi_test_" + uid());
        return new RefundScenario(buyer, seller, store, product, master, sub, item, payment);
    }

    // ── create refund request ─────────────────────────────────────────────────

    @Test
    void create_refund_request_within_window_returns_200() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));

        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(s.item().getId());
        req.setReason("Item arrived damaged");

        HttpEntity<DtoRefundRequest> http = new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer())));
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> response = restTemplate.exchange(
                "/api/refunds", HttpMethod.POST, http, com.fasterxml.jackson.databind.JsonNode.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("PENDING", response.getBody().path("payload").path("status").asText());
        String customerName = response.getBody().path("payload").path("customerName").asText();
        assertFalse(customerName.isBlank());
        assertFalse(customerName.contains("@"));
        assertTrue(customerName.contains("***"));
    }

    @Test
    void create_refund_request_outside_7_day_window_returns_error() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(8));

        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(s.item().getId());
        req.setReason("Late return attempt");

        HttpEntity<DtoRefundRequest> http = new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer())));
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/refunds", HttpMethod.POST, http, String.class);

        assertNotEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void create_duplicate_refund_request_returns_error() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));

        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(s.item().getId());
        req.setReason("First attempt");

        HttpEntity<DtoRefundRequest> http = new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer())));
        restTemplate.exchange("/api/refunds", HttpMethod.POST, http, String.class);

        ResponseEntity<String> second = restTemplate.exchange(
                "/api/refunds", HttpMethod.POST, http, String.class);

        assertNotEquals(HttpStatus.OK, second.getStatusCode());
    }

    // ── approve refund ────────────────────────────────────────────────────────

    @Test
    void approve_refund_calls_stripe_and_status_becomes_refunded() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));

        wireMockServer.stubFor(post(urlEqualTo("/v1/refunds"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "id": "re_test_001",
                                  "object": "refund",
                                  "amount": 10000,
                                  "status": "succeeded",
                                  "payment_intent": "%s"
                                }
                                """.formatted(s.payment().getPaymentIntentId()))));

        // Create refund request via HTTP
        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(s.item().getId());
        req.setReason("Product defective");

        HttpEntity<DtoRefundRequest> createHttp = new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer())));
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> created = restTemplate.exchange(
                "/api/refunds", HttpMethod.POST, createHttp, com.fasterxml.jackson.databind.JsonNode.class);
        assertEquals(HttpStatus.OK, created.getStatusCode());
        long refundId = created.getBody().path("payload").path("id").asLong();

        // Approve refund via HTTP (seller)
        HttpEntity<Void> approveHttp = new HttpEntity<>(bearerHeaders(tokenFor(s.seller())));
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> approved = restTemplate.exchange(
                "/api/refunds/" + refundId + "/approve?storeId=" + s.store().getId(),
                HttpMethod.PATCH, approveHttp, com.fasterxml.jackson.databind.JsonNode.class);

        assertEquals(HttpStatus.OK, approved.getStatusCode());
        assertEquals("REFUNDED", approved.getBody().path("payload").path("status").asText());
        wireMockServer.verify(postRequestedFor(urlEqualTo("/v1/refunds")));
    }

    @Test
    void reject_refund_sets_status_to_rejected() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));

        // Create refund request
        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(s.item().getId());
        req.setReason("Item missing");

        HttpEntity<DtoRefundRequest> createHttp = new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer())));
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> created = restTemplate.exchange(
                "/api/refunds", HttpMethod.POST, createHttp, com.fasterxml.jackson.databind.JsonNode.class);
        long refundId = created.getBody().path("payload").path("id").asLong();

        // Reject refund
        var rejectBody = new com.vendora.refund.dto.DtoRejectRefundRequest();
        rejectBody.setRejectionReason("Reason not valid");

        HttpEntity<com.vendora.refund.dto.DtoRejectRefundRequest> rejectHttp =
                new HttpEntity<>(rejectBody, bearerHeaders(tokenFor(s.seller())));
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> rejected = restTemplate.exchange(
                "/api/refunds/" + refundId + "/reject?storeId=" + s.store().getId(),
                HttpMethod.PATCH, rejectHttp, com.fasterxml.jackson.databind.JsonNode.class);

        assertEquals(HttpStatus.OK, rejected.getStatusCode());
        assertEquals("REJECTED", rejected.getBody().path("payload").path("status").asText());
    }
    // ── IDOR: caller must own the storeId they pass ───────────────────────────

    @Test
    void approve_refund_by_another_corporate_user_passing_victim_store_id_is_rejected_without_stripe_call() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        User attacker = createActiveUser(uid() + "@attacker.com", "pass", RoleType.CORPORATE);
        createStore(attacker);

        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(s.item().getId());
        req.setReason("Item broken");
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> created = restTemplate.exchange(
                "/api/refunds", HttpMethod.POST, new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer()))),
                com.fasterxml.jackson.databind.JsonNode.class);
        long refundId = created.getBody().path("payload").path("id").asLong();

        int stripeCallsBefore = wireMockServer.countRequestsMatching(postRequestedFor(urlEqualTo("/v1/refunds")).build()).getCount();

        ResponseEntity<String> approved = restTemplate.exchange(
                "/api/refunds/" + refundId + "/approve?storeId=" + s.store().getId(),
                HttpMethod.PATCH, new HttpEntity<>(bearerHeaders(tokenFor(attacker))), String.class);

        assertNotEquals(HttpStatus.OK, approved.getStatusCode());
        assertEquals(stripeCallsBefore,
                wireMockServer.countRequestsMatching(postRequestedFor(urlEqualTo("/v1/refunds")).build()).getCount());
        assertEquals(RefundRequestStatus.PENDING, refundRequestRepository.findById(refundId).orElseThrow().getStatus());
    }

    @Test
    void reject_refund_by_another_corporate_user_passing_victim_store_id_is_rejected() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        User attacker = createActiveUser(uid() + "@attacker.com", "pass", RoleType.CORPORATE);
        createStore(attacker);

        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(s.item().getId());
        req.setReason("Item broken");
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> created = restTemplate.exchange(
                "/api/refunds", HttpMethod.POST, new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer()))),
                com.fasterxml.jackson.databind.JsonNode.class);
        long refundId = created.getBody().path("payload").path("id").asLong();

        var rejectBody = new com.vendora.refund.dto.DtoRejectRefundRequest();
        rejectBody.setRejectionReason("nope");
        ResponseEntity<String> rejected = restTemplate.exchange(
                "/api/refunds/" + refundId + "/reject?storeId=" + s.store().getId(),
                HttpMethod.PATCH, new HttpEntity<>(rejectBody, bearerHeaders(tokenFor(attacker))), String.class);

        assertNotEquals(HttpStatus.OK, rejected.getStatusCode());
        assertEquals(RefundRequestStatus.PENDING, refundRequestRepository.findById(refundId).orElseThrow().getStatus());
    }
}
