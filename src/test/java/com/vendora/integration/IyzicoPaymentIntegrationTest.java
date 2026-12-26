package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.PaymentReconciler;
import com.vendora.payment.domain.Payment;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.payment.internal.PaymentPage;
import com.vendora.payment.internal.PaymentPageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

/** iyzico over HTTP: choosing it, coming back from its page, and money that arrives too late. */
class IyzicoPaymentIntegrationTest extends BaseIntegrationTest {

    private static final String START = "/payment/iyzipos/checkoutform/initialize/auth/ecom";
    private static final String RESULT = "/payment/iyzipos/checkoutform/auth/ecom/detail";

    @Autowired PaymentPageRepository pages;
    @Autowired PaymentReconciler reconciler;

    private record Buyer(User user, Order order) {
    }

    private Buyer buyer() {
        User user = createActiveUser(uid() + "@iyzico.com", "pass", RoleType.INDIVIDUAL);
        return new Buyer(user, createOrder(user, createAddress(user), null, OrderStatus.PENDING));
    }

    private ResponseEntity<JsonNode> pay(Buyer buyer, String provider) {
        String body = "{\"orderId\":%d%s}".formatted(buyer.order().getId(),
                provider == null ? "" : ",\"provider\":\"" + provider + "\"");
        HttpHeaders headers = bearerHeaders(tokenFor(buyer.user()));
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange("/api/payments/create", HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    /** Opens an iyzico page for the order and returns its token. */
    private String openPage(Buyer buyer) {
        String token = "tok-" + uid();
        IYZICO.stubFor(post(START).withRequestBody(containing("\"order-" + buyer.order().getId() + "\"")).willReturn(okJson("""
                {"status":"success","token":"%s","tokenExpireTime":1800,"paymentPageUrl":"https://pay.test?token=%s"}"""
                .formatted(token, token))));
        pageIs(token, "{\"status\":\"failure\",\"errorCode\":\"5122\"}");
        ResponseEntity<JsonNode> answer = pay(buyer, "IYZICO");
        assertEquals(HttpStatus.OK, answer.getStatusCode());
        assertEquals("https://pay.test?token=" + token, answer.getBody().path("payload").path("redirectUrl").asText());
        return token;
    }

    private static void pageIs(String token, String answer) {
        IYZICO.stubFor(post(RESULT).withRequestBody(containing(token)).willReturn(okJson(answer)));
    }

    private static void pageIsPaid(String token, String charge) {
        pageIs(token, """
                {"status":"success","paymentStatus":"SUCCESS","fraudStatus":1,"paymentId":"%s","paidPrice":100.0,"currency":"TRY"}"""
                .formatted(charge));
    }

    /** What the buyer's browser does: a form POST coming from iyzico's site, without our cookies. */
    private HttpResponse<Void> comeBack(String token) {
        try { // the plain client shows the redirect instead of following it
            return HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(restTemplate.getRootUri() + "/api/payments/iyzico/callback"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .header("Origin", "https://sandbox-cpp.iyzipay.com")
                            .POST(HttpRequest.BodyPublishers.ofString("token=" + token)).build(),
                    HttpResponse.BodyHandlers.discarding());
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertSentTo(String path, HttpResponse<Void> answer) {
        assertEquals(303, answer.statusCode());
        assertEquals("http://localhost:4200/individual/orders" + path, answer.headers().firstValue("Location").orElse(null));
    }

    private Payment payment(Buyer buyer) {
        return paymentRepository.findByOrderId(buyer.order().getId()).orElseThrow();
    }

    private OrderStatus status(Buyer buyer) {
        return orderRepository.findById(buyer.order().getId()).orElseThrow().getStatus();
    }

    private static void refundWorks(String charge) {
        IYZICO.stubFor(get(urlPathEqualTo("/v2/reporting/payment/details")).withQueryParam("paymentId", equalTo(charge))
                .willReturn(okJson("{\"status\":\"success\",\"payments\":[]}")));
        IYZICO.stubFor(post("/v2/payment/refund").withRequestBody(containing(charge)).willReturn(okJson("{\"status\":\"success\"}")));
    }

    private static void assertRefundedOnce(String charge) throws Exception {
        var calls = postRequestedFor(urlEqualTo("/v2/payment/refund")).withRequestBody(containing(charge));
        for (int i = 0; i < 50 && IYZICO.findAll(calls).isEmpty(); i++) {
            Thread.sleep(100); // the refund runs after commit on another thread
        }
        IYZICO.verify(1, calls.withRequestBody(containing("\"unexpected-" + charge + "\"")).withRequestBody(containing("\"price\":\"100.0")));
    }

    // ── choosing a provider ──────────────────────────────────────────────────

    @Test
    void methodsListsTheProvidersThatAreSetUp() {
        JsonNode body = restTemplate.exchange("/api/payments/methods", HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(tokenFor(buyer().user()))), JsonNode.class).getBody();

        assertEquals("[\"STRIPE\",\"IYZICO\"]", body.path("payload").toString());
    }

    @Test
    void withoutAProviderStripeIsUsedAndItsPageIsReturnedToo() {
        Buyer buyer = buyer();
        STRIPE.stubFor(post("/v1/checkout/sessions").withRequestBody(containing("=" + buyer.order().getId() + "&"))
                .willReturn(okJson("{\"id\":\"cs_%s\",\"object\":\"checkout.session\",\"url\":\"https://stripe.test/pay\"}".formatted(uid()))));

        JsonNode payload = pay(buyer, null).getBody().path("payload");

        assertEquals("https://stripe.test/pay", payload.path("redirectUrl").asText());
        assertEquals("STRIPE", payload.path("provider").asText());
        assertTrue(payload.path("transactionKey").asText().startsWith("cs_"));
    }

    // ── coming back ──────────────────────────────────────────────────────────

    @Test
    void aPaidPageMarksTheOrderPaid() {
        Buyer buyer = buyer();
        String token = openPage(buyer);
        pageIsPaid(token, "9001" + buyer.order().getId());

        assertSentTo("?payment=success&orderId=" + buyer.order().getId(), comeBack(token));

        assertEquals(OrderStatus.PAID, status(buyer));
        assertEquals(PaymentStatus.SUCCESS, payment(buyer).getStatus());
        assertEquals(PaymentProvider.IYZICO, payment(buyer).getProvider());
        assertEquals("9001" + buyer.order().getId(), payment(buyer).getPaymentIntentId());
    }

    /** Anyone can post a token; only iyzico's own answer counts. */
    @Test
    void comingBackWithoutPayingChangesNothing() {
        Buyer buyer = buyer();
        String token = openPage(buyer);

        assertSentTo("?payment=cancel&orderId=" + buyer.order().getId(), comeBack(token));

        assertEquals(OrderStatus.PENDING, status(buyer));
        assertEquals(PaymentStatus.PENDING, payment(buyer).getStatus());
    }

    @Test
    void anUnknownTokenIsNotEvenLookedUpAtIyzico() {
        assertSentTo("", comeBack("tok-made-up"));

        IYZICO.verify(0, postRequestedFor(urlEqualTo(RESULT)).withRequestBody(containing("tok-made-up")));
    }

    @Test
    void whenIyzicoIsDownTheBuyerStillLandsOnTheOrders() {
        Buyer buyer = buyer();
        String token = openPage(buyer);
        IYZICO.stubFor(post(RESULT).withRequestBody(containing(token)).willReturn(serverError()));

        assertSentTo("?payment=pending&orderId=" + buyer.order().getId(), comeBack(token));

        pageIsPaid(token, "9002" + buyer.order().getId());
        reconciler.sweep();
        assertEquals(OrderStatus.PAID, status(buyer));
    }

    @Test
    void theWebhookMarksTheOrderPaidToo() {
        Buyer buyer = buyer();
        String token = openPage(buyer);
        pageIsPaid(token, "9003" + buyer.order().getId());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        var answer = restTemplate.exchange("/api/payments/iyzico/webhook", HttpMethod.POST,
                new HttpEntity<>("{\"iyziEventType\":\"CHECKOUT_FORM_AUTH\",\"token\":\"" + token + "\"}", headers), String.class);

        assertEquals(HttpStatus.OK, answer.getStatusCode());
        assertEquals(OrderStatus.PAID, status(buyer));
    }

    // ── pages that cannot be closed ──────────────────────────────────────────

    /** Nobody comes back and no webhook arrives: the job itself has to find this money. */
    @Test
    void aPagePaidAfterTheOrderWasCancelledIsFoundAndRefunded() throws Exception {
        Buyer buyer = buyer();
        String token = openPage(buyer);
        HttpHeaders auth = bearerHeaders(tokenFor(buyer.user()));
        restTemplate.exchange("/api/orders/" + buyer.order().getId() + "/cancel", HttpMethod.PUT, new HttpEntity<>(auth), String.class);
        assertEquals(OrderStatus.CANCELLED, status(buyer));
        String charge = "9004" + buyer.order().getId();
        pageIsPaid(token, charge);
        refundWorks(charge);

        reconciler.sweep();
        reconciler.sweep();

        assertRefundedOnce(charge);
        assertEquals(OrderStatus.CANCELLED, status(buyer));
    }

    @Test
    void anOlderPagePaidAfterTheNewOneIsRefunded() throws Exception {
        Buyer buyer = buyer();
        String older = openPage(buyer);
        String newer = openPage(buyer);
        String first = "9005" + buyer.order().getId();
        String second = "9006" + buyer.order().getId();
        pageIsPaid(newer, first);
        comeBack(newer);
        pageIsPaid(older, second);
        refundWorks(second);

        assertSentTo("?payment=success&orderId=" + buyer.order().getId(), comeBack(older));

        assertRefundedOnce(second);
        assertEquals(first, payment(buyer).getPaymentIntentId());
        assertEquals(PaymentStatus.SUCCESS, payment(buyer).getStatus());
    }

    @Test
    void anUnpaidPageIsForgottenOnceItCanNoLongerBePaid() {
        Buyer buyer = buyer();
        String token = openPage(buyer);
        reconciler.sweep();
        PaymentPage page = pages.findByProviderAndProviderRef(PaymentProvider.IYZICO, token).orElseThrow();
        page.setPayableUntil(LocalDateTime.now().minusHours(2));
        pages.save(page);

        reconciler.sweep();

        assertTrue(pages.findByProviderAndProviderRef(PaymentProvider.IYZICO, token).isEmpty());
    }

    // ── nothing to pay ───────────────────────────────────────────────────────

    @Test
    void aFreeOrderIsPaidWithoutAskingAnyProvider() {
        Buyer buyer = buyer();
        Order order = orderRepository.findById(buyer.order().getId()).orElseThrow();
        order.setGrandTotal(BigDecimal.ZERO);
        orderRepository.save(order);

        JsonNode payload = pay(buyer, "IYZICO").getBody().path("payload");

        assertEquals("SUCCESS", payload.path("status").asText());
        assertTrue(payload.path("redirectUrl").isNull());
        assertEquals(OrderStatus.PAID, status(buyer));
        IYZICO.verify(0, postRequestedFor(urlEqualTo(START)).withRequestBody(containing("\"order-" + order.getId() + "\"")));
        assertEquals(List.of(), pages.findAll().stream().filter(p -> p.getOrderId().equals(order.getId())).toList());
    }
}
