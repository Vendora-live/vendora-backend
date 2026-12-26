package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.refund.internal.RefundExecution;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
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
import org.junit.jupiter.api.Test;
import org.springframework.http.*;

import java.time.LocalDateTime;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

class RefundIntegrationTest extends BaseIntegrationTest {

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

        stubRefund(s.payment(), okJson("{\"id\":\"re_test_001\",\"object\":\"refund\",\"status\":\"succeeded\"}"));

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
        STRIPE.verify(1, refundCallsFor(s.payment()));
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

        int stripeCallsBefore = STRIPE.countRequestsMatching(postRequestedFor(urlEqualTo("/v1/refunds")).build()).getCount();

        ResponseEntity<String> approved = restTemplate.exchange(
                "/api/refunds/" + refundId + "/approve?storeId=" + s.store().getId(),
                HttpMethod.PATCH, new HttpEntity<>(bearerHeaders(tokenFor(attacker))), String.class);

        assertNotEquals(HttpStatus.OK, approved.getStatusCode());
        assertEquals(stripeCallsBefore,
                STRIPE.countRequestsMatching(postRequestedFor(urlEqualTo("/v1/refunds")).build()).getCount());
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

    // ── safe refund: the money goes back once, whatever happens on the way ────

    @Autowired
    private RefundExecution refundExecution;

    private static final ResponseDefinitionBuilder REFUNDED =
            okJson("{\"id\":\"re_ok\",\"object\":\"refund\",\"status\":\"succeeded\"}");
    private static final ResponseDefinitionBuilder REFUSED = jsonResponse(
            "{\"error\":{\"type\":\"invalid_request_error\",\"code\":\"insufficient_funds\",\"message\":\"no\"}}", 400);

    private static void stubRefund(Payment payment, ResponseDefinitionBuilder answer) {
        STRIPE.stubFor(post(urlEqualTo("/v1/refunds"))
                .withRequestBody(containing(payment.getPaymentIntentId())).willReturn(answer));
    }

    private static RequestPatternBuilder refundCallsFor(Payment payment) {
        return postRequestedFor(urlEqualTo("/v1/refunds")).withRequestBody(containing(payment.getPaymentIntentId()));
    }

    private static List<String> keysSentFor(Payment payment) {
        return STRIPE.findAll(refundCallsFor(payment)).stream().map(r -> r.getHeader("Idempotency-Key")).toList();
    }

    private Long requestRefund(RefundScenario s, OrderItem item) {
        DtoRefundRequest req = new DtoRefundRequest();
        req.setOrderItemId(item.getId());
        req.setReason("broken");
        JsonNode body = restTemplate.exchange("/api/refunds", HttpMethod.POST,
                new HttpEntity<>(req, bearerHeaders(tokenFor(s.buyer()))), JsonNode.class).getBody();
        return body.path("payload").path("id").asLong();
    }

    private ResponseEntity<JsonNode> approve(RefundScenario s, Long refundId) {
        return restTemplate.exchange("/api/refunds/" + refundId + "/approve?storeId=" + s.store().getId(),
                HttpMethod.PATCH, new HttpEntity<>(bearerHeaders(tokenFor(s.seller()))), JsonNode.class);
    }

    private RefundRequest refund(Long id) {
        return refundRequestRepository.findById(id).orElseThrow();
    }

    private void waitingSince(Long refundId, LocalDateTime since) {
        RefundRequest refund = refund(refundId);
        refund.setProcessingSince(since);
        refundRequestRepository.save(refund);
    }

    private int stock(RefundScenario s) {
        return productRepository.findById(s.product().getId()).orElseThrow().getStockQuantity();
    }

    @Test
    void timeoutThenRetryRefundsOnce() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        Long id = requestRefund(s, s.item());
        stubRefund(s.payment(), aResponse().withFault(Fault.EMPTY_RESPONSE));

        ResponseEntity<JsonNode> answer = approve(s, id);

        assertEquals(HttpStatus.OK, answer.getStatusCode());
        assertEquals("APPROVED", answer.getBody().path("payload").path("status").asText());
        assertEquals(100, stock(s));
        assertNotEquals(HttpStatus.OK, approve(s, id).getStatusCode()); // the seller cannot send it a second time

        stubRefund(s.payment(), REFUNDED);
        refundExecution.finishWaiting(); // too young: the first answer may still come
        assertEquals(RefundRequestStatus.APPROVED, refund(id).getStatus());
        waitingSince(id, LocalDateTime.now().minusMinutes(3));
        refundExecution.finishWaiting();
        refundExecution.finishWaiting();

        assertEquals(RefundRequestStatus.REFUNDED, refund(id).getStatus());
        assertEquals("re_ok", refund(id).getProviderRefundId());
        assertEquals(102, stock(s));
        assertEquals(PaymentStatus.REFUNDED, paymentRepository.findByOrderId(s.master().getId()).orElseThrow().getStatus());
        assertEquals(Set.of("refund-" + id + "-1"), Set.copyOf(keysSentFor(s.payment())));
    }

    @Test
    void aRefundWithoutAnAnswerIsNotSentAgainOnceTheKeyMayBeForgotten() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        Long id = requestRefund(s, s.item());
        RefundRequest refund = refund(id);
        refund.setStatus(RefundRequestStatus.APPROVED);
        refund.setProcessingSince(LocalDateTime.now().minusHours(24));
        refundRequestRepository.save(refund);

        refundExecution.finishWaiting();

        assertEquals(List.of(), keysSentFor(s.payment()));
        assertEquals(RefundRequestStatus.APPROVED, refund(id).getStatus());
        assertNull(refund(id).getProcessingSince());
    }

    @Test
    void doubleApproveRefundsOnce() throws Exception {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        Long id = requestRefund(s, s.item());
        stubRefund(s.payment(), okJson("{\"id\":\"re_ok\",\"object\":\"refund\",\"status\":\"succeeded\"}").withFixedDelay(300));

        var first = CompletableFuture.supplyAsync(() -> approve(s, id));
        var second = CompletableFuture.supplyAsync(() -> approve(s, id));
        long ok = java.util.stream.Stream.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS))
                .filter(r -> r.getStatusCode() == HttpStatus.OK).count();

        assertEquals(1, ok);
        assertEquals(1, keysSentFor(s.payment()).size());
        assertEquals(102, stock(s));
    }

    @Test
    void providerRejectionIsSavedAsFailed() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        Long id = requestRefund(s, s.item());
        stubRefund(s.payment(), REFUSED);

        ResponseEntity<JsonNode> answer = approve(s, id);

        assertEquals(HttpStatus.BAD_REQUEST, answer.getStatusCode());
        assertEquals("REFUND_STRIPE_FAILED", answer.getBody().path("exception").path("errorKey").asText());
        assertEquals(RefundRequestStatus.FAILED, refund(id).getStatus());
        assertEquals(100, stock(s));
        assertEquals(0L, requestRefund(s, s.item()), "a second request next to the failed one is refused");
    }

    @Test
    void failedRefundCanBeApprovedAgain() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        Long id = requestRefund(s, s.item());
        stubRefund(s.payment(), REFUSED);
        approve(s, id);
        stubRefund(s.payment(), REFUNDED);

        assertEquals("REFUNDED", approve(s, id).getBody().path("payload").path("status").asText());

        assertEquals(List.of("refund-" + id + "-1", "refund-" + id + "-2"), keysSentFor(s.payment()).stream().sorted().toList());
        assertEquals(OrderStatus.REFUNDED, orderRepository.findById(s.sub().getId()).orElseThrow().getStatus());
    }

    /** Items worth 150.00, only 100.00 paid (order from before the discount was spread over the items). */
    @Test
    void refundTotalNeverExceedsPaid() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        OrderItem cheap = createOrderItem(s.sub(), s.product(), 1);
        Long big = requestRefund(s, s.item());
        Long small = requestRefund(s, cheap);
        RefundRequest inFlight = refund(small); // 50.00 already on its way
        inFlight.setStatus(RefundRequestStatus.APPROVED);
        inFlight.setProcessingSince(LocalDateTime.now());
        refundRequestRepository.save(inFlight);
        stubRefund(s.payment(), REFUNDED);

        approve(s, big);

        STRIPE.verify(1, refundCallsFor(s.payment()).withRequestBody(containing("amount=5000")));
        assertEquals(0, new java.math.BigDecimal("50.00").compareTo(refund(big).getRefundAmount()));
    }

    /** Two backends run the job; iyzico would really pay the same refund twice. */
    @Test
    void aWaitingRefundIsAskedAgainByOneWorkerAtATime() throws Exception {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        Long id = requestRefund(s, s.item());
        stubRefund(s.payment(), aResponse().withFault(Fault.EMPTY_RESPONSE));
        approve(s, id);
        waitingSince(id, LocalDateTime.now().minusMinutes(3));
        int before = keysSentFor(s.payment()).size();
        stubRefund(s.payment(), okJson("{\"id\":\"re_ok\",\"object\":\"refund\",\"status\":\"succeeded\"}").withFixedDelay(800));

        var first = CompletableFuture.runAsync(refundExecution::finishWaiting);
        var second = CompletableFuture.runAsync(refundExecution::finishWaiting);
        CompletableFuture.allOf(first, second).get(30, TimeUnit.SECONDS);

        assertEquals(1, keysSentFor(s.payment()).size() - before);
        assertEquals(RefundRequestStatus.REFUNDED, refund(id).getStatus());
    }

    @Test
    void aFreeItemIsTakenBackWithoutAskingTheProvider() {
        RefundScenario s = buildDeliveredScenario(LocalDateTime.now().minusDays(1));
        Payment payment = paymentRepository.findByOrderId(s.master().getId()).orElseThrow();
        payment.setAmount(java.math.BigDecimal.ZERO);
        payment.setPaymentIntentId(null);
        paymentRepository.save(payment);
        Long id = requestRefund(s, s.item());
        RefundRequest refund = refund(id);
        refund.setRefundAmount(java.math.BigDecimal.ZERO);
        refundRequestRepository.save(refund);

        assertEquals("REFUNDED", approve(s, id).getBody().path("payload").path("status").asText());

        assertEquals(102, stock(s));
        assertEquals(List.of(), keysSentFor(s.payment()));
    }
}
