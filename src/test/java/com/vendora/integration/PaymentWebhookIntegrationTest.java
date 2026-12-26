package com.vendora.integration;

import org.springframework.http.HttpStatusCode;
import com.vendora.account.domain.Address;
import com.vendora.order.domain.Order;
import com.vendora.payment.domain.Payment;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Formatter;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

class PaymentWebhookIntegrationTest extends BaseIntegrationTest {

    @Value("${stripe.webhook.secret}")
    private String webhookSecret;

    // ── helpers ───────────────────────────────────────────────────────────────

    private String buildSignatureHeader(String payload, String secret, long timestamp) throws Exception {
        String signed = timestamp + "." + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] raw = mac.doFinal(signed.getBytes(StandardCharsets.UTF_8));

        Formatter fmt = new Formatter();
        for (byte b : raw) fmt.format("%02x", b);
        return "t=" + timestamp + ",v1=" + fmt;
    }

    private String checkoutCompletedPayload(long orderId, String sessionId, String paymentIntentId) {
        return """
                {
                  "id": "evt_test_001",
                  "object": "event",
                  "type": "checkout.session.completed",
                  "data": {
                    "object": {
                      "id": "%s",
                      "object": "checkout.session",
                      "payment_intent": "%s",
                      "payment_status": "paid", "amount_total": 10000, "currency": "try",
                      "metadata": { "orderId": "%d", "site": "http://localhost:4200" }
                    }
                  }
                }
                """.formatted(sessionId, paymentIntentId, orderId);
    }

    private String checkoutExpiredPayload(long orderId, String sessionId) {
        return """
                {
                  "id": "evt_test_002",
                  "object": "event",
                  "type": "checkout.session.expired",
                  "data": {
                    "object": {
                      "id": "%s",
                      "object": "checkout.session",
                      "payment_intent": null,
                      "payment_status": "paid", "amount_total": 10000, "currency": "try",
                      "metadata": { "orderId": "%d", "site": "http://localhost:4200" }
                    }
                  }
                }
                """.formatted(sessionId, orderId);
    }

    // ── test data ─────────────────────────────────────────────────────────────

    private record WebhookScenario(Order order, Payment payment) {}

    private WebhookScenario createPendingOrderWithPayment() {
        User user = createActiveUser(uid() + "@webhook.com", "pass", com.vendora.account.domain.RoleType.INDIVIDUAL);
        Address address = createAddress(user);
        Order order = createOrder(user, address, null, OrderStatus.PENDING);
        Payment payment = createPendingPayment(order, "cs_test_" + uid());
        return new WebhookScenario(order, payment);
    }

    // ── tests ─────────────────────────────────────────────────────────────────

    @Test
    void valid_checkout_completed_event_updates_payment_to_success() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        String sessionId = s.payment().getTransactionKey();
        String paymentIntentId = "pi_test_" + uid();
        String payload = checkoutCompletedPayload(s.order().getId(), sessionId, paymentIntentId);

        long timestamp = System.currentTimeMillis() / 1000;
        String sig = buildSignatureHeader(payload, webhookSecret, timestamp);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Stripe-Signature", sig);

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/payments/webhook", HttpMethod.POST,
                new HttpEntity<>(payload, headers), String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());

        Payment updated = paymentRepository.findByOrderId(s.order().getId()).orElseThrow();
        assertEquals(PaymentStatus.SUCCESS, updated.getStatus());
        assertEquals(paymentIntentId, updated.getPaymentIntentId());
    }

    @Test
    void valid_checkout_expired_event_updates_payment_to_failed() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        String sessionId = s.payment().getTransactionKey();
        String payload = checkoutExpiredPayload(s.order().getId(), sessionId);

        long timestamp = System.currentTimeMillis() / 1000;
        String sig = buildSignatureHeader(payload, webhookSecret, timestamp);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Stripe-Signature", sig);

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/payments/webhook", HttpMethod.POST,
                new HttpEntity<>(payload, headers), String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());

        Payment updated = paymentRepository.findByOrderId(s.order().getId()).orElseThrow();
        assertEquals(PaymentStatus.FAILED, updated.getStatus());
    }

    @Test
    void badSignatureReturns400() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        String payload = checkoutCompletedPayload(s.order().getId(), "cs_fake", "pi_fake");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Stripe-Signature", "t=1234,v1=invalidsignature");

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/payments/webhook", HttpMethod.POST,
                new HttpEntity<>(payload, headers), String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(PaymentStatus.PENDING, paymentRepository.findByOrderId(s.order().getId()).orElseThrow().getStatus());
    }

    private HttpStatusCode send(String payload) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Stripe-Signature", buildSignatureHeader(payload, webhookSecret, System.currentTimeMillis() / 1000));
        return restTemplate.exchange("/api/payments/webhook", HttpMethod.POST,
                new HttpEntity<>(payload, headers), String.class).getStatusCode();
    }

    private void assertRefundedOnce(String chargeRef) throws Exception {
        var calls = postRequestedFor(urlEqualTo("/v1/refunds")).withRequestBody(containing(chargeRef));
        for (int i = 0; i < 50 && STRIPE.findAll(calls).isEmpty(); i++) {
            Thread.sleep(100); // the refund runs after commit on another thread
        }
        STRIPE.verify(1, calls.withHeader("Idempotency-Key", equalTo("unexpected-" + chargeRef))
                .withRequestBody(containing("amount=10000")));
    }

    private static void stubRefund(String chargeRef) {
        STRIPE.stubFor(post(urlEqualTo("/v1/refunds")).withRequestBody(containing(chargeRef))
                .willReturn(okJson("{\"id\":\"re_1\",\"object\":\"refund\",\"status\":\"succeeded\"}")));
    }

    @Test
    void secondWebhookForPaidOrderReturns200() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        String charge = "pi_" + uid();
        String payload = checkoutCompletedPayload(s.order().getId(), s.payment().getTransactionKey(), charge);

        assertEquals(HttpStatus.OK, send(payload));
        assertEquals(HttpStatus.OK, send(payload));

        Thread.sleep(300);
        STRIPE.verify(0, postRequestedFor(urlEqualTo("/v1/refunds")).withRequestBody(containing(charge)));
        assertEquals(OrderStatus.PAID, orderRepository.findById(s.order().getId()).orElseThrow().getStatus());
    }

    @Test
    void oldSessionExpiryDoesNotFailNewPayment() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();

        assertEquals(HttpStatus.OK, send(checkoutExpiredPayload(s.order().getId(), "cs_older")));

        assertEquals(PaymentStatus.PENDING, paymentRepository.findByOrderId(s.order().getId()).orElseThrow().getStatus());
    }

    @Test
    void paymentForCancelledOrderIsRefunded() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        Order order = orderRepository.findById(s.order().getId()).orElseThrow();
        com.vendora.order.domain.OrderTestStates.withStatus(order, OrderStatus.CANCELLED);
        orderRepository.save(order);
        String charge = "pi_" + uid();
        stubRefund(charge);

        assertEquals(HttpStatus.OK, send(checkoutCompletedPayload(order.getId(), s.payment().getTransactionKey(), charge)));

        assertRefundedOnce(charge);
        assertEquals(OrderStatus.CANCELLED, orderRepository.findById(order.getId()).orElseThrow().getStatus());
    }

    @Test
    void secondPaidSessionIsRefundedAndTheFirstStays() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        String first = "pi_" + uid();
        String second = "pi_" + uid();
        stubRefund(second);
        send(checkoutCompletedPayload(s.order().getId(), s.payment().getTransactionKey(), first));

        assertEquals(HttpStatus.OK, send(checkoutCompletedPayload(s.order().getId(), "cs_other", second)));

        assertRefundedOnce(second);
        Payment payment = paymentRepository.findByOrderId(s.order().getId()).orElseThrow();
        assertEquals(first, payment.getPaymentIntentId());
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
    }

    @Test
    void wrongAmountIsNotAccepted() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        String payload = checkoutCompletedPayload(s.order().getId(), s.payment().getTransactionKey(), "pi_" + uid())
                .replace("10000", "100");

        assertEquals(HttpStatus.OK, send(payload));

        assertEquals(PaymentStatus.PENDING, paymentRepository.findByOrderId(s.order().getId()).orElseThrow().getStatus());
        assertEquals(OrderStatus.PENDING, orderRepository.findById(s.order().getId()).orElseThrow().getStatus());
    }

    @Test
    void adminCanNoLongerSetAPaymentToPaidByHand() {
        WebhookScenario s = createPendingOrderWithPayment();
        User admin = createActiveUser(uid() + "@admin.com", "pass", com.vendora.account.domain.RoleType.ADMIN);

        var answer = restTemplate.exchange("/api/payments/order/" + s.order().getId() + "/status?newStatus=SUCCESS",
                HttpMethod.PUT, new HttpEntity<>(bearerHeaders(tokenFor(admin))), String.class);

        assertFalse(answer.getStatusCode().is2xxSuccessful());
        assertEquals(PaymentStatus.PENDING, paymentRepository.findByOrderId(s.order().getId()).orElseThrow().getStatus());
    }
}
