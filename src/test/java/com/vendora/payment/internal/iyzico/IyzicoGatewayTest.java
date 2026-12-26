package com.vendora.payment.internal.iyzico;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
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

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.junit.jupiter.api.Assertions.*;

/** Answers are copied from the iyzico sandbox (December 2026). */
class IyzicoGatewayTest {

    private static final String START = "/payment/iyzipos/checkoutform/initialize/auth/ecom";
    private static final String RESULT = "/payment/iyzipos/checkoutform/auth/ecom/detail";
    private static final String REFUND = "/v2/payment/refund";
    private static final String REPORT = "/v2/reporting/payment/details";
    private static final String SECRET = "unit-secret";
    private static final RefundCommand COMMAND = new RefundCommand("39542894", new BigDecimal("20.00"), "refund-5-1");
    private static final WireMockServer IYZICO = new WireMockServer(options().dynamicPort());

    private final ObjectMapper json = new ObjectMapper();
    private IyzicoGateway gateway;

    @BeforeAll
    static void start() {
        IYZICO.start();
    }

    @AfterAll
    static void stop() {
        IYZICO.stop();
    }

    @BeforeEach
    void setUp() {
        IYZICO.resetAll();
        gateway = new IyzicoGateway("unit-key", SECRET, IYZICO.baseUrl(), "http://localhost:8080", json);
    }

    private static PaymentStart order(String firstName) {
        return new PaymentStart(7L, new BigDecimal("40.15"), "TRY",
                new PaymentStart.Buyer(3L, firstName, "Çığ", "buyer@test.com", "İnönü Mah. No:1 Kadikoy", "Istanbul"),
                PaymentStart.Mode.WEB_PAGE, "http://ok", "http://no");
    }

    private static String hmac(String text) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static void assertSigned(LoggedRequest request, String path) throws Exception {
        String header = request.getHeader("Authorization");
        assertTrue(header.startsWith("IYZWSv2 "));
        String[] parts = new String(Base64.getDecoder().decode(header.substring(8)), StandardCharsets.UTF_8).split("&");
        String random = parts[1].substring("randomKey:".length());
        assertEquals("apiKey:unit-key", parts[0]);
        assertEquals("signature:" + hmac(random + path + request.getBodyAsString()), parts[2]);
    }

    // ── start ────────────────────────────────────────────────────────────────

    @Test
    void start_opens_a_signed_payment_page_for_the_exact_price() throws Exception {
        IYZICO.stubFor(post(START).willReturn(okJson("""
                {"status":"success","token":"tok-1","tokenExpireTime":1800,"paymentPageUrl":"https://pay.test?token=tok-1"}""")));

        StartedPayment started = gateway.start(order("Şükrü"));

        assertEquals(new StartedPayment("tok-1", "https://pay.test?token=tok-1", null, Duration.ofMinutes(30)), started);
        LoggedRequest sent = IYZICO.findAll(postRequestedFor(urlEqualTo(START))).get(0);
        assertSigned(sent, START);
        JsonNode body = json.readTree(sent.getBody());
        assertEquals("40.15", body.path("price").asText());
        assertEquals("40.15", body.path("paidPrice").asText());
        assertEquals("40.15", body.path("basketItems").path(0).path("price").asText());
        assertEquals("TRY", body.path("currency").asText());
        assertEquals("[1]", body.path("enabledInstallments").toString()); // instalments can change the price
        assertEquals("http://localhost:8080/api/payments/iyzico/callback", body.path("callbackUrl").asText());
        assertEquals("Şükrü", body.path("buyer").path("name").asText());
        assertEquals("Şükrü Çığ", body.path("billingAddress").path("contactName").asText());
    }

    @Test
    void a_buyer_without_a_name_can_still_pay() throws Exception {
        IYZICO.stubFor(post(START).willReturn(okJson("""
                {"status":"success","token":"t","tokenExpireTime":1800,"paymentPageUrl":"https://pay.test"}""")));

        gateway.start(order(null));

        assertEquals("-", json.readTree(IYZICO.findAll(postRequestedFor(urlEqualTo(START))).get(0).getBody())
                .path("buyer").path("name").asText());
    }

    @Test
    void a_refused_start_is_not_an_outage_but_a_broken_line_is() {
        IYZICO.stubFor(post(START).willReturn(okJson("{\"status\":\"failure\",\"errorCode\":\"5004\",\"errorMessage\":\"price\"}")));
        assertFalse(assertThrows(PaymentProviderException.class, () -> gateway.start(order("A"))).isOutage());

        IYZICO.stubFor(post(START).willReturn(aResponse().withFault(Fault.EMPTY_RESPONSE)));
        assertTrue(assertThrows(PaymentProviderException.class, () -> gateway.start(order("A"))).isOutage());

        IYZICO.stubFor(post(START).willReturn(aResponse().withStatus(502).withBody("<html>bad gateway</html>")));
        assertTrue(assertThrows(PaymentProviderException.class, () -> gateway.start(order("A"))).isOutage());

        IYZICO.stubFor(post(START).willReturn(okJson("{\"status\":\"failure\",\"errorCode\":50000}"))); // too many requests
        assertTrue(assertThrows(PaymentProviderException.class, () -> gateway.start(order("A"))).isOutage());
    }

    // ── fetch / close ────────────────────────────────────────────────────────

    private static void result(String body) {
        IYZICO.stubFor(post(RESULT).willReturn(okJson(body)));
    }

    @Test
    void a_paid_page_reports_the_charge_and_what_the_card_was_charged() {
        result("""
                {"status":"success","paymentStatus":"SUCCESS","fraudStatus":1,"paymentId":"39542894","price":51.00000000,
                 "paidPrice":52.50000000,"currency":"TRY","token":"tok-1"}""");

        ProviderPayment found = gateway.fetch("tok-1");

        assertEquals(ProviderPayment.Status.PAID, found.status());
        assertEquals("tok-1", found.providerRef());
        assertEquals("39542894", found.chargeRef());
        assertEquals(0, new BigDecimal("52.50").compareTo(found.amount()));
        assertEquals("TRY", found.currency());
    }

    @ParameterizedTest
    @CsvSource({"SUCCESS,0,PROCESSING", "SUCCESS,-1,CLOSED", "FAILURE,1,CLOSED", "INIT_THREEDS,1,OPEN",
            "CALLBACK_THREEDS,1,OPEN", "INIT_BANK_TRANSFER,1,OPEN"})
    void only_a_final_unsuspicious_success_counts_as_paid(String payment, int fraud, ProviderPayment.Status expected) {
        result("{\"status\":\"success\",\"paymentStatus\":\"%s\",\"fraudStatus\":%d,\"paymentId\":\"1\"}".formatted(payment, fraud));

        assertEquals(expected, gateway.fetch("tok-1").status());
    }

    @Test
    void a_page_nobody_paid_yet_is_open_and_an_unknown_one_is_closed() {
        result("{\"status\":\"failure\",\"errorCode\":\"5122\"}");
        assertEquals(ProviderPayment.Status.OPEN, gateway.fetch("tok-1").status());

        result("{\"status\":\"failure\",\"errorCode\":\"5124\"}");
        assertEquals(ProviderPayment.Status.CLOSED, gateway.fetch("tok-1").status());
    }

    @Test
    void wrong_keys_never_look_like_an_unpaid_page() {
        result("{\"status\":\"failure\",\"errorCode\":\"1000\"}");

        assertThrows(PaymentProviderException.class, () -> gateway.fetch("tok-1"));
    }

    @Test
    void an_open_page_cannot_be_closed() {
        assertEquals(CloseResult.CANNOT_CLOSE, gateway.close("tok-1"));
    }

    // ── refund: iyzico repeats a repeated refund, so the gateway has to look first ───────────────

    private static String report(String... refunds) {
        return "{\"status\":\"success\",\"payments\":[{\"paymentId\":39542894,\"itemTransactions\":[{\"refunds\":["
                + String.join(",", refunds) + "]}]}]}";
    }

    private static String refunded(String key) {
        return "{\"refundTxId\":3817143,\"refundConversationId\":\"" + key + "\",\"refundPrice\":20.0,\"refundStatus\":1}";
    }

    private static void reports(String body) {
        IYZICO.stubFor(get(urlPathEqualTo(REPORT)).willReturn(okJson(body)));
    }

    @Test
    void refund_sends_the_amount_with_our_key() throws Exception {
        reports(report(refunded("refund-4-1")));
        IYZICO.stubFor(post(REFUND).willReturn(okJson("{\"status\":\"success\",\"refundHostReference\":\"host-1\"}")));

        assertEquals(RefundOutcome.succeeded("host-1"), gateway.refund(COMMAND));

        LoggedRequest looked = IYZICO.findAll(getRequestedFor(urlPathEqualTo(REPORT))).get(0);
        assertEquals("39542894", looked.queryParameter("paymentId").firstValue());
        assertSigned(looked, REPORT); // without the query string, otherwise iyzico answers 401
        LoggedRequest sent = IYZICO.findAll(postRequestedFor(urlEqualTo(REFUND))).get(0);
        assertSigned(sent, REFUND);
        JsonNode body = json.readTree(sent.getBody());
        assertEquals("refund-5-1", body.path("conversationId").asText());
        assertEquals("39542894", body.path("paymentId").asText());
        assertEquals("20.00", body.path("price").asText());
    }

    @Test
    void a_refund_iyzico_already_made_is_not_sent_again() {
        reports(report(refunded("refund-5-1")));

        assertEquals(RefundOutcome.succeeded("3817143"), gateway.refund(COMMAND));

        IYZICO.verify(0, postRequestedFor(urlEqualTo(REFUND)));
    }

    @Test
    void when_iyzico_cannot_be_asked_nothing_is_sent() {
        IYZICO.stubFor(get(urlPathEqualTo(REPORT)).willReturn(aResponse().withStatus(401)
                .withBody("{\"status\":401,\"errorCode\":\"8\"}")));
        assertEquals(RefundOutcome.Result.UNKNOWN, gateway.refund(COMMAND).result());

        IYZICO.stubFor(get(urlPathEqualTo(REPORT)).willReturn(aResponse().withFault(Fault.EMPTY_RESPONSE)));
        assertEquals(RefundOutcome.Result.UNKNOWN, gateway.refund(COMMAND).result());

        IYZICO.verify(0, postRequestedFor(urlEqualTo(REFUND)));
    }

    @Test
    void no_answer_is_unknown_a_clear_no_is_rejected_and_try_later_is_unknown() {
        reports(report());

        IYZICO.stubFor(post(REFUND).willReturn(aResponse().withFault(Fault.EMPTY_RESPONSE)));
        assertEquals(RefundOutcome.Result.UNKNOWN, gateway.refund(COMMAND).result());

        IYZICO.stubFor(post(REFUND).willReturn(okJson("{\"status\":\"failure\",\"errorCode\":\"5267\",\"retryable\":false}")));
        assertEquals(RefundOutcome.Result.REJECTED, gateway.refund(COMMAND).result());

        IYZICO.stubFor(post(REFUND).willReturn(okJson("{\"status\":\"failure\",\"errorCode\":\"10223\",\"retryable\":true}")));
        assertEquals(RefundOutcome.Result.UNKNOWN, gateway.refund(COMMAND).result());
    }

    /** Two workers at once: the second full refund is refused, but the money did go back. */
    @Test
    void a_refusal_because_the_same_refund_just_went_through_is_a_success() {
        IYZICO.stubFor(get(urlPathEqualTo(REPORT)).inScenario("race").whenScenarioStateIs(STARTED)
                .willReturn(okJson(report())).willSetStateTo("refunded"));
        IYZICO.stubFor(get(urlPathEqualTo(REPORT)).inScenario("race").whenScenarioStateIs("refunded")
                .willReturn(okJson(report(refunded("refund-5-1")))));
        IYZICO.stubFor(post(REFUND).willReturn(okJson("{\"status\":\"failure\",\"errorCode\":\"5267\",\"retryable\":false}")));

        assertEquals(RefundOutcome.succeeded("3817143"), gateway.refund(COMMAND));
    }

    // ── webhook ──────────────────────────────────────────────────────────────

    private static final String EVENT = """
            {"iyziEventType":"CHECKOUT_FORM_AUTH","iyziPaymentId":39542894,"token":"tok-1",
             "paymentConversationId":"order-7","status":"SUCCESS"}""";

    @Test
    void a_webhook_only_says_which_page_to_look_at() {
        ProviderNotification notification = gateway.parseWebhook(EVENT, Map.of());

        assertEquals(ProviderNotification.Type.LOOK, notification.type());
        assertEquals("tok-1", notification.payment().providerRef());
    }

    @Test
    void a_signature_is_checked_when_iyzico_sends_one() throws Exception {
        String right = hmac(SECRET + "CHECKOUT_FORM_AUTH" + "39542894" + "tok-1" + "order-7" + "SUCCESS");
        assertEquals(ProviderNotification.Type.LOOK,
                gateway.parseWebhook(EVENT, Map.of("X-IYZ-SIGNATURE-V3", right)).type());

        BaseException ex = assertThrows(BaseException.class,
                () -> gateway.parseWebhook(EVENT, Map.of("X-IYZ-SIGNATURE-V3", "00")));
        assertEquals(MessageType.PAYMENT_WEBHOOK_INVALID, ex.getMessageType());
    }

    @Test
    void other_events_are_ignored_and_garbage_is_refused() {
        assertEquals(ProviderNotification.Type.IGNORED, gateway.parseWebhook("{\"status\":\"SUCCESS\"}", Map.of()).type());
        assertThrows(BaseException.class, () -> gateway.parseWebhook("not json", Map.of()));
    }
}
