package com.vendora.integration;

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
                      "metadata": { "orderId": "%d" }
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
                      "metadata": { "orderId": "%d" }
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

    /**
     * Order mails are @Async: they must get plain values built in the webhook thread.
     * Passing entities let the mail thread lazy-load through the webhook's Hibernate
     * session at the same time, which crashed the webhook with a 500.
     */
    @Test
    @SuppressWarnings("unchecked")
    void paid_webhook_passes_plain_mail_items_to_async_order_emails() throws Exception {
        User buyer = createActiveUser(uid() + "@webhook.com", "pass", com.vendora.account.domain.RoleType.INDIVIDUAL);
        Address address = createAddress(buyer);
        com.vendora.store.domain.Store store = createStore(
                createActiveUser(uid() + "@seller.com", "pass", com.vendora.account.domain.RoleType.CORPORATE));
        com.vendora.catalog.domain.Product product = createProduct(store, new java.math.BigDecimal("40.00"));
        Order master = createOrder(buyer, address, null, OrderStatus.PENDING);
        Order sub = createOrder(buyer, address, master, OrderStatus.PENDING);
        sub.setStore(store);
        orderRepository.save(sub);
        createOrderItem(sub, product, 2);
        Payment payment = createPendingPayment(master, "cs_test_" + uid());

        String payload = checkoutCompletedPayload(master.getId(), payment.getTransactionKey(), "pi_test_" + uid());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Stripe-Signature", buildSignatureHeader(payload, webhookSecret, System.currentTimeMillis() / 1000));

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/payments/webhook", HttpMethod.POST, new HttpEntity<>(payload, headers), String.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());

        org.mockito.ArgumentCaptor<java.util.List<com.vendora.notification.OrderMailItem>> storeItems =
                org.mockito.ArgumentCaptor.forClass(java.util.List.class);
        org.mockito.Mockito.verify(emailService).sendNewOrderNotificationToStore(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(master.getId().toString()),
                storeItems.capture(), org.mockito.ArgumentMatchers.any());
        assertEquals(java.util.List.of(new com.vendora.notification.OrderMailItem("Test Product", 2, new java.math.BigDecimal("40.00"))),
                storeItems.getValue());

        org.mockito.ArgumentCaptor<java.util.List<com.vendora.notification.OrderMailItem>> buyerItems =
                org.mockito.ArgumentCaptor.forClass(java.util.List.class);
        org.mockito.Mockito.verify(emailService).sendOrderConfirmationEmail(
                org.mockito.ArgumentMatchers.eq(buyer.getEmail()), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), buyerItems.capture(), org.mockito.ArgumentMatchers.any());
        assertEquals(storeItems.getValue(), buyerItems.getValue());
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
    void webhook_with_invalid_signature_returns_500() throws Exception {
        WebhookScenario s = createPendingOrderWithPayment();
        String payload = checkoutCompletedPayload(s.order().getId(), "cs_fake", "pi_fake");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Stripe-Signature", "t=1234,v1=invalidsignature");

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/payments/webhook", HttpMethod.POST,
                new HttpEntity<>(payload, headers), String.class);

        assertNotEquals(HttpStatus.OK, response.getStatusCode());
    }
}
