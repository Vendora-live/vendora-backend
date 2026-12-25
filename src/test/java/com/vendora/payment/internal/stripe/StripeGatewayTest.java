package com.vendora.payment.internal.stripe;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.internal.CloseResult;
import com.vendora.payment.internal.PaymentStart;
import com.vendora.payment.internal.ProviderNotification;
import com.vendora.payment.internal.ProviderPayment;
import com.vendora.payment.internal.RefundCommand;
import com.vendora.payment.internal.StartedPayment;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.*;

/** The real SDK against a fake Stripe: what we send, and how each answer is translated. */
class StripeGatewayTest {

    private static final String SECRET = "whsec_unit_dummy";
    private static final String SITE = "http://localhost:4200";
    private static final WireMockServer STRIPE = new WireMockServer(options().dynamicPort());

    private StripeGateway gateway;

    @BeforeAll
    static void start() {
        STRIPE.start();
    }

    @AfterAll
    static void stop() {
        STRIPE.stop();
    }

    @BeforeEach
    void setUp() {
        STRIPE.resetAll();
        gateway = new StripeGateway("sk_test_dummy", SECRET, STRIPE.baseUrl(), SITE);
    }

    private static ResponseDefinitionBuilder json(int status, String body) {
        return aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body);
    }

    private static ResponseDefinitionBuilder error(int status, String code) {
        return json(status, "{\"error\":{\"type\":\"invalid_request_error\",\"code\":\"%s\",\"message\":\"no\"}}".formatted(code));
    }

    private static String lastBody(String path) {
        return URLDecoder.decode(STRIPE.findAll(postRequestedFor(urlEqualTo(path))).get(0).getBodyAsString(),
                StandardCharsets.UTF_8);
    }

    private static PaymentStart order(PaymentStart.Mode mode) {
        return new PaymentStart(7L, new BigDecimal("40.15"), "TRY", new PaymentStart.Buyer(3L, "A", "B", "buyer@test.com", "Street 1", "Istanbul"), mode, SITE + "/ok", SITE + "/no");
    }

    // ── start ────────────────────────────────────────────────────────────────

    @Test
    void web_payment_opens_a_checkout_page_for_the_exact_amount() {
        STRIPE.stubFor(post("/v1/checkout/sessions").willReturn(json(200,
                "{\"id\":\"cs_1\",\"object\":\"checkout.session\",\"url\":\"https://pay.test/1\"}")));

        StartedPayment started = gateway.start(order(PaymentStart.Mode.WEB_PAGE));

        assertEquals(new StartedPayment("cs_1", "https://pay.test/1", null, null), started);
        String sent = lastBody("/v1/checkout/sessions");
        assertTrue(sent.contains("[unit_amount]=4015"), sent);
        assertTrue(sent.contains("[currency]=try"), sent);
        assertTrue(sent.contains("metadata[orderId]=7"), sent);
        assertTrue(sent.contains("metadata[site]=" + SITE), sent);
        assertTrue(sent.contains("payment_intent_data[metadata][site]=" + SITE), sent);
    }

    @Test
    void mobile_payment_creates_an_intent_with_a_client_secret() {
        STRIPE.stubFor(post("/v1/payment_intents").willReturn(json(200,
                "{\"id\":\"pi_1\",\"object\":\"payment_intent\",\"client_secret\":\"pi_1_secret\"}")));

        assertEquals(new StartedPayment("pi_1", null, "pi_1_secret", null), gateway.start(order(PaymentStart.Mode.MOBILE_SHEET)));

        String sent = lastBody("/v1/payment_intents");
        assertTrue(sent.contains("amount=4015"), sent);
        assertTrue(sent.contains("metadata[orderId]=7"), sent);
    }

    @Test
    void outage_and_refusal_are_different_errors() {
        STRIPE.stubFor(post("/v1/payment_intents").willReturn(json(500, "{\"error\":{\"message\":\"down\"}}")));
        PaymentProviderException outage = assertThrows(PaymentProviderException.class,
                () -> gateway.start(order(PaymentStart.Mode.MOBILE_SHEET)));
        assertEquals(MessageType.PAYMENT_PROVIDER_UNAVAILABLE, outage.getMessageType());

        STRIPE.stubFor(post("/v1/payment_intents").willReturn(error(400, "amount_too_small")));
        PaymentProviderException refused = assertThrows(PaymentProviderException.class,
                () -> gateway.start(order(PaymentStart.Mode.MOBILE_SHEET)));
        assertEquals(MessageType.PAYMENT_FAILED, refused.getMessageType());
    }

    // ── fetch ────────────────────────────────────────────────────────────────

    @ParameterizedTest
    @CsvSource({"succeeded,PAID", "processing,PROCESSING", "requires_capture,PROCESSING", "canceled,CLOSED",
            "requires_payment_method,OPEN", "requires_action,OPEN"})
    void intent_status_is_translated(String stripe, ProviderPayment.Status expected) {
        STRIPE.stubFor(get("/v1/payment_intents/pi_1").willReturn(json(200, """
                {"id":"pi_1","object":"payment_intent","status":"%s","amount":4015,"amount_received":4015,
                 "currency":"try","client_secret":"s"}""".formatted(stripe))));

        ProviderPayment payment = gateway.fetch("pi_1");

        assertEquals(expected, payment.status());
        assertEquals("pi_1", payment.chargeRef());
        assertEquals("s", payment.clientSecret());
        assertEquals(new BigDecimal("40.15"), payment.amount());
        assertEquals("TRY", payment.currency());
    }

    @ParameterizedTest
    @CsvSource({"complete,paid,PAID", "open,unpaid,OPEN", "expired,unpaid,CLOSED", "complete,unpaid,PROCESSING"})
    void checkout_status_is_translated(String status, String paid, ProviderPayment.Status expected) {
        STRIPE.stubFor(get("/v1/checkout/sessions/cs_1").willReturn(json(200, """
                {"id":"cs_1","object":"checkout.session","status":"%s","payment_status":"%s","amount_total":4015,
                 "currency":"try","payment_intent":"pi_9"}""".formatted(status, paid))));

        ProviderPayment payment = gateway.fetch("cs_1");

        assertEquals(expected, payment.status());
        assertEquals("pi_9", payment.chargeRef());
        assertEquals(new BigDecimal("40.15"), payment.amount());
    }

    @Test
    void a_reference_that_is_not_from_stripe_is_closed_without_a_call() {
        assertEquals(ProviderPayment.Status.CLOSED, gateway.fetch("manual-1").status());
        assertEquals(CloseResult.CLOSED, gateway.close("manual-1"));
        assertTrue(STRIPE.getAllServeEvents().isEmpty());
    }

    // ── close ────────────────────────────────────────────────────────────────

    @Test
    void close_expires_a_checkout_and_cancels_an_intent() {
        STRIPE.stubFor(post("/v1/checkout/sessions/cs_1/expire").willReturn(json(200, "{\"id\":\"cs_1\",\"object\":\"checkout.session\"}")));
        STRIPE.stubFor(post("/v1/payment_intents/pi_1/cancel").willReturn(json(200, "{\"id\":\"pi_1\",\"object\":\"payment_intent\"}")));

        assertEquals(CloseResult.CLOSED, gateway.close("cs_1"));
        assertEquals(CloseResult.CLOSED, gateway.close("pi_1"));
    }

    @Test
    void close_reports_a_payment_that_won_the_race() {
        STRIPE.stubFor(post("/v1/payment_intents/pi_1/cancel").willReturn(error(400, "payment_intent_unexpected_state")));
        STRIPE.stubFor(get("/v1/payment_intents/pi_1").willReturn(json(200,
                "{\"id\":\"pi_1\",\"object\":\"payment_intent\",\"status\":\"succeeded\",\"amount_received\":1,\"currency\":\"try\"}")));

        assertEquals(CloseResult.ALREADY_PAID, gateway.close("pi_1"));
    }

    @Test
    void close_never_claims_closed_while_a_payment_is_processing() {
        STRIPE.stubFor(post("/v1/payment_intents/pi_1/cancel").willReturn(error(400, "payment_intent_unexpected_state")));
        STRIPE.stubFor(get("/v1/payment_intents/pi_1").willReturn(json(200,
                "{\"id\":\"pi_1\",\"object\":\"payment_intent\",\"status\":\"processing\",\"amount\":1,\"currency\":\"try\"}")));

        assertThrows(PaymentProviderException.class, () -> gateway.close("pi_1"));
    }

    // ── refund ───────────────────────────────────────────────────────────────

    private RefundOutcome refund() {
        return gateway.refund(new RefundCommand("pi_1", new BigDecimal("40.15"), "refund-5-1"));
    }

    @Test
    void refund_sends_amount_and_idempotency_key() {
        STRIPE.stubFor(post("/v1/refunds").willReturn(json(200, "{\"id\":\"re_1\",\"object\":\"refund\",\"status\":\"succeeded\"}")));

        assertEquals(RefundOutcome.succeeded("re_1"), refund());

        STRIPE.verify(1, postRequestedFor(urlEqualTo("/v1/refunds")).withHeader("Idempotency-Key", equalTo("refund-5-1")));
        assertTrue(lastBody("/v1/refunds").contains("amount=4015"));
        assertTrue(lastBody("/v1/refunds").contains("payment_intent=pi_1"));
    }

    @Test
    void refund_refused_by_stripe_is_rejected() {
        STRIPE.stubFor(post("/v1/refunds").willReturn(error(400, "insufficient_funds")));
        assertEquals(RefundOutcome.Result.REJECTED, refund().result());

        STRIPE.stubFor(post("/v1/refunds").willReturn(json(200, "{\"id\":\"re_1\",\"object\":\"refund\",\"status\":\"failed\"}")));
        assertEquals(RefundOutcome.Result.REJECTED, refund().result());
    }

    @Test
    void refund_of_money_already_returned_counts_as_done() {
        STRIPE.stubFor(post("/v1/refunds").willReturn(error(400, "charge_already_refunded")));
        assertEquals(RefundOutcome.Result.SUCCEEDED, refund().result());
    }

    /** Here the money may have moved: calling it a failure would lead to a second refund. */
    @Test
    void refund_without_a_clear_answer_is_unknown() {
        STRIPE.stubFor(post("/v1/refunds").willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        assertEquals(RefundOutcome.Result.UNKNOWN, refund().result());

        for (int status : new int[]{409, 429, 500, 503}) {
            STRIPE.stubFor(post("/v1/refunds").willReturn(error(status, "x")));
            assertEquals(RefundOutcome.Result.UNKNOWN, refund().result(), "HTTP " + status);
        }
    }

    // ── webhook ──────────────────────────────────────────────────────────────

    private ProviderNotification webhook(String type, String object) {
        String body = "{\"id\":\"evt_1\",\"object\":\"event\",\"type\":\"%s\",\"data\":{\"object\":%s}}".formatted(type, object);
        return gateway.parseWebhook(body, Map.of("Stripe-Signature", StripeSignatures.sign(body, SECRET)));
    }

    private static String session(String paymentStatus, String metadata) {
        return """
                {"id":"cs_1","object":"checkout.session","payment_status":"%s","payment_intent":"pi_1",
                 "amount_total":4015,"currency":"try","metadata":%s}""".formatted(paymentStatus, metadata);
    }

    private static final String OURS = "{\"orderId\":\"7\",\"site\":\"" + SITE + "\"}";

    @Test
    void paid_checkout_becomes_a_paid_notification() {
        ProviderNotification n = webhook("checkout.session.completed", session("paid", OURS));

        assertEquals(ProviderNotification.Type.PAID, n.type());
        assertEquals(7L, n.orderId());
        assertEquals("cs_1", n.payment().providerRef());
        assertEquals("pi_1", n.payment().chargeRef());
        assertEquals(new BigDecimal("40.15"), n.payment().amount());
    }

    @Test
    void completed_but_unpaid_checkout_is_ignored() {
        assertEquals(ProviderNotification.Type.IGNORED, webhook("checkout.session.completed", session("unpaid", OURS)).type());
    }

    @Test
    void expired_checkout_and_paid_intent_are_recognised() {
        assertEquals(ProviderNotification.Type.EXPIRED, webhook("checkout.session.expired", session("unpaid", OURS)).type());

        ProviderNotification n = webhook("payment_intent.succeeded", """
                {"id":"pi_1","object":"payment_intent","status":"succeeded","amount_received":4015,"currency":"try",
                 "metadata":%s}""".formatted(OURS));
        assertEquals(ProviderNotification.Type.PAID, n.type());
        assertEquals("pi_1", n.payment().chargeRef());
    }

    /** Local and staging can share one Stripe account: order 7 there is not order 7 here. */
    @Test
    void events_of_another_installation_are_ignored() {
        assertEquals(ProviderNotification.Type.IGNORED, webhook("checkout.session.completed",
                session("paid", "{\"orderId\":\"7\",\"site\":\"https://staging.test\"}")).type());
        assertEquals(ProviderNotification.Type.IGNORED, webhook("checkout.session.completed",
                session("paid", "{\"orderId\":\"7\"}")).type());
        assertEquals(ProviderNotification.Type.IGNORED, webhook("customer.created",
                "{\"id\":\"cus_1\",\"object\":\"customer\"}").type());
    }

    @Test
    void wrong_or_missing_signature_is_a_client_error() {
        for (Map<String, String> headers : java.util.List.of(Map.of("Stripe-Signature", "t=1,v1=bad"), Map.<String, String>of())) {
            BaseException ex = assertThrows(BaseException.class, () -> gateway.parseWebhook("{}", headers));
            assertEquals(MessageType.PAYMENT_WEBHOOK_INVALID, ex.getMessageType());
        }
    }
}
