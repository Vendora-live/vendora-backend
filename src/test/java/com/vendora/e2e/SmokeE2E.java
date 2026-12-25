package com.vendora.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stripe.Stripe;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One ordered flow over real HTTP against the real backend image (see Phase 5.1, task 4).
 * Run with: ./mvnw verify -Pe2e
 */
@Tag("e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SmokeE2E {

    private static final String PASSWORD = "E2e-pass-123";
    private static final ObjectMapper JSON = new ObjectMapper();

    private E2EStack stack;
    private final HttpClient http = HttpClient.newHttpClient();
    private final String run = UUID.randomUUID().toString().substring(0, 8);

    private final String buyerEmail = "buyer-" + run + "@e2e.test";
    private final String sellerEmail = "seller-" + run + "@e2e.test";
    private final String otherBuyerEmail = "other-" + run + "@e2e.test";
    private final String adminEmail = "admin-" + run + "@e2e.test";

    private String buyerToken;
    private String buyerRefreshToken;
    private String sellerToken;
    private String adminToken;
    private long storeId;
    private long productId;
    private long orderId;
    private long subOrderId;
    private long orderItemId;

    @BeforeAll
    void startStack() throws Exception {
        stack = E2EStack.start();
    }

    @AfterAll
    void stopStack() {
        if (stack != null) {
            stack.close();
        }
    }

    @Test
    void buyerPurchasesGetsRefundedAndStrangerCannotReadTheOrder() throws Exception {
        step1_registerVerifyAndLogin();
        step2_buyerTwoFactor();
        step3_sellerApprovedAndAddsProduct();
        step4_cartOrderPaymentWebhook();
        step5_shipDeliverRefund();
        step6_otherBuyerCannotReadOrder();
    }

    // ── steps ─────────────────────────────────────────────────────────────────

    private void step1_registerVerifyAndLogin() throws Exception {
        for (String email : new String[]{buyerEmail, sellerEmail, otherBuyerEmail}) {
            Resp reg = call("POST", "/api/auth/register", null, JSON.createObjectNode()
                    .put("email", email).put("firstName", "E2E").put("lastName", "User").put("password", PASSWORD));
            assertEquals(200, reg.status, reg.raw);

            String mail = awaitMail(email, "Vendora hesabını doğrula");
            Matcher token = Pattern.compile("verify-email\\?token=([^\"&<\\s]+)").matcher(mail);
            assertTrue(token.find(), "verification link missing in mail: " + mail);
            assertEquals(200, call("GET", "/api/auth/verify-email?token=" + token.group(1), null, null).status);
        }

        JsonNode auth = login(buyerEmail);
        assertEquals("INDIVIDUAL", auth.path("role").asText());
        buyerToken = auth.path("accessToken").asText();
        buyerRefreshToken = auth.path("refreshToken").asText();
        assertFalse(buyerToken.isBlank());
    }

    private void step2_buyerTwoFactor() throws Exception {
        String secret = ok(call("GET", "/api/users/2fa/setup", buyerToken, null)).path("secret").asText();
        assertFalse(secret.isBlank());
        JsonNode enabled = ok(call("POST", "/api/users/2fa/enable", buyerToken,
                JSON.createObjectNode().put("code", totp(secret))));
        assertEquals(10, enabled.path("recoveryCodes").size());

        // the session from before enabling 2FA ends here
        ok(call("POST", "/api/auth/mobile/logout", null, JSON.createObjectNode().put("refreshToken", buyerRefreshToken)));

        JsonNode pending = login(buyerEmail);
        assertTrue(pending.path("requiresTwoFactor").asBoolean());
        assertTrue(pending.path("accessToken").isNull(), "no access token before the 2FA code");

        JsonNode full = ok(call("POST", "/api/auth/mobile/verify-totp", null, JSON.createObjectNode()
                .put("pendingToken", pending.path("twoFactorPendingToken").asText()).put("code", totp(secret))));
        buyerToken = full.path("accessToken").asText();
        assertFalse(buyerToken.isBlank());
    }

    private void step3_sellerApprovedAndAddsProduct() throws Exception {
        sellerToken = login(sellerEmail).path("accessToken").asText();
        long applicationId = ok(call("POST", "/api/corporate-applications", sellerToken, JSON.createObjectNode()
                .put("companyName", "E2E Store " + run).put("reason", "smoke test"))).path("id").asLong();

        seedAdmin();
        adminToken = login(adminEmail).path("accessToken").asText();
        ok(call("PUT", "/api/corporate-applications/" + applicationId + "/review", adminToken,
                JSON.createObjectNode().put("status", "APPROVED").put("adminNote", "ok")));

        JsonNode seller = login(sellerEmail); // the role is part of the login, so sign in again
        assertEquals("CORPORATE", seller.path("role").asText());
        sellerToken = seller.path("accessToken").asText();
        storeId = seller.path("storeId").asLong();
        assertTrue(storeId > 0, "approved seller must own a store");

        JsonNode product = ok(call("POST", "/api/products", sellerToken, JSON.createObjectNode()
                .put("name", "E2E Product").put("description", "d").put("sku", "E2E-" + run)
                .put("unitPrice", 25.50).put("stockQuantity", 10).put("storeId", storeId)));
        productId = product.path("id").asLong();
        assertEquals(10, stock());
    }

    private void step4_cartOrderPaymentWebhook() throws Exception {
        long addressId = ok(call("POST", "/api/addresses", buyerToken, JSON.createObjectNode()
                .put("city", "Istanbul").put("district", "Kadikoy").put("fullAddress", "E2E street 1")
                .put("phoneNumber", "5550000000").put("zipCode", "34000"))).path("id").asLong();
        ok(call("POST", "/api/carts/add-item", buyerToken,
                JSON.createObjectNode().put("productId", productId).put("quantity", 2)));

        JsonNode order = ok(call("POST", "/api/orders/create", buyerToken, JSON.createObjectNode().put("addressId", addressId)));
        orderId = order.path("id").asLong();
        assertEquals("PENDING", order.path("status").asText());
        assertEquals(1, order.path("subOrders").size());
        subOrderId = order.path("subOrders").get(0).path("id").asLong();
        orderItemId = order.path("subOrders").get(0).path("items").get(0).path("id").asLong();

        stack.stripe().stubFor(post(urlEqualTo("/v1/checkout/sessions")).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\":\"cs_test_e2e\",\"object\":\"checkout.session\",\"url\":\"https://stripe.test/pay\"}")));
        JsonNode payment = ok(call("POST", "/api/payments/create", buyerToken, JSON.createObjectNode().put("orderId", orderId)));
        assertEquals("PENDING", payment.path("status").asText());
        assertEquals("cs_test_e2e", payment.path("transactionKey").asText());
        String sessionRequest = URLDecoder.decode(
                stack.stripe().findAll(postRequestedFor(urlEqualTo("/v1/checkout/sessions"))).get(0).getBodyAsString(),
                StandardCharsets.UTF_8);
        assertTrue(sessionRequest.contains("metadata[orderId]=" + orderId), sessionRequest);

        String event = """
                {"id":"evt_e2e","object":"event","api_version":"%s","type":"checkout.session.completed",
                 "data":{"object":{"id":"cs_test_e2e","object":"checkout.session","payment_intent":"pi_e2e",
                 "payment_status":"paid","amount_total":5100,"currency":"try",
                 "metadata":{"orderId":"%d","site":"http://localhost:4200"}}}}""".formatted(Stripe.API_VERSION, orderId);

        // a forged signature must change nothing
        Resp forged = webhook(event, "whsec_not_the_real_secret");
        assertFalse(forged.status / 100 == 2, "forged webhook accepted: " + forged.raw);
        assertEquals("PENDING", orderStatus());
        assertEquals("PENDING", paymentStatus());

        assertEquals(200, webhook(event, E2EStack.WEBHOOK_SECRET).status);
        assertEquals("PAID", orderStatus());
        assertEquals("PAID", subOrderStatus());
        assertEquals("SUCCESS", paymentStatus());
        assertEquals(8, stock());
        awaitMail(buyerEmail, "Siparişiniz Onaylandı #" + orderId);
        awaitMail(sellerEmail, "Yeni Sipariş #" + orderId);
    }

    private void step5_shipDeliverRefund() throws Exception {
        long shipmentId = ok(call("POST", "/api/shipments/initialize", sellerToken, JSON.createObjectNode()
                .put("childOrderId", subOrderId).put("warehouse", "WH-1").put("mode", "STANDARD"))).path("id").asLong();
        assertEquals("SHIPPED", orderStatus());
        awaitMail(buyerEmail, "Siparişiniz Kargoya Verildi! #" + orderId);

        // only an admin can mark a shipment delivered today
        ok(call("PUT", "/api/shipments/" + shipmentId + "/status?newStatus=DELIVERED", adminToken, null));
        assertEquals("DELIVERED", orderStatus());
        awaitMail(buyerEmail, "Siparişiniz Teslim Edildi #" + orderId);

        long refundId = ok(call("POST", "/api/refunds", buyerToken, JSON.createObjectNode()
                .put("orderItemId", orderItemId).put("reason", "changed my mind"))).path("id").asLong();

        stack.stripe().stubFor(post(urlEqualTo("/v1/refunds")).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\":\"re_e2e\",\"object\":\"refund\",\"status\":\"succeeded\"}")));
        JsonNode refund = ok(call("PATCH", "/api/refunds/" + refundId + "/approve?storeId=" + storeId, sellerToken, null));
        assertEquals("REFUNDED", refund.path("status").asText());

        var refundCalls = stack.stripe().findAll(postRequestedFor(urlEqualTo("/v1/refunds")));
        assertEquals(1, refundCalls.size());
        String refundRequest = URLDecoder.decode(refundCalls.get(0).getBodyAsString(), StandardCharsets.UTF_8);
        assertTrue(refundRequest.contains("payment_intent=pi_e2e"), refundRequest);
        assertTrue(refundRequest.contains("amount=5100"), refundRequest); // 2 x 25.50
        assertEquals("REFUNDED", orderStatus());
        assertEquals("REFUNDED", paymentStatus());
        assertEquals(10, stock());
    }

    private void step6_otherBuyerCannotReadOrder() throws Exception {
        String otherToken = login(otherBuyerEmail).path("accessToken").asText();
        Resp resp = call("GET", "/api/orders/" + orderId, otherToken, null);
        assertFalse(resp.status / 100 == 2, "another buyer could read the order: " + resp.raw);
        assertFalse(resp.raw.contains(buyerEmail));
        assertEquals(200, call("GET", "/api/orders/" + orderId, buyerToken, null).status); // the owner still can
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private record Resp(int status, JsonNode json, String raw) {
    }

    private Resp call(String method, String path, String token, JsonNode body) throws Exception {
        return send(method, path, token, body == null ? null : body.toString(), null);
    }

    private Resp send(String method, String path, String token, String body, String stripeSignature) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(stack.backendUrl() + path))
                .timeout(Duration.ofSeconds(30))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            req.header("Content-Type", "application/json");
        }
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        if (stripeSignature != null) {
            req.header("Stripe-Signature", stripeSignature);
        }
        HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        JsonNode json = res.body().isBlank() ? null : tryParse(res.body());
        return new Resp(res.statusCode(), json, res.body());
    }

    private static JsonNode tryParse(String text) {
        try {
            return JSON.readTree(text);
        } catch (Exception e) {
            return null;
        }
    }

    /** Asserts HTTP 200 and returns the "payload" of the ApiResponse wrapper. */
    private JsonNode ok(Resp resp) {
        assertEquals(200, resp.status, resp.raw);
        return resp.json.path("payload");
    }

    private JsonNode login(String email) throws Exception {
        return ok(call("POST", "/api/auth/mobile/login", null,
                JSON.createObjectNode().put("email", email).put("password", PASSWORD)));
    }

    private String totp(String secret) throws Exception {
        long bucket = new SystemTimeProvider().getTime() / 30;
        return new DefaultCodeGenerator().generate(secret, bucket);
    }

    private Resp webhook(String payload, String secret) throws Exception {
        long ts = System.currentTimeMillis() / 1000;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = HexFormat.of().formatHex(mac.doFinal((ts + "." + payload).getBytes(StandardCharsets.UTF_8)));
        return send("POST", "/api/payments/webhook", null, payload, "t=" + ts + ",v1=" + sig);
    }

    private String orderStatus() throws Exception {
        return ok(call("GET", "/api/orders/" + orderId, buyerToken, null)).path("status").asText();
    }

    private String subOrderStatus() throws Exception {
        return ok(call("GET", "/api/orders/" + orderId, buyerToken, null)).path("subOrders").get(0).path("status").asText();
    }

    private String paymentStatus() throws Exception {
        return ok(call("GET", "/api/payments/order/" + orderId, buyerToken, null)).path("status").asText();
    }

    private int stock() throws Exception {
        return ok(call("GET", "/api/products/" + productId, null, null)).path("stockQuantity").asInt();
    }

    /** No API creates an admin, so the test database gets one by SQL. */
    private void seedAdmin() throws Exception {
        try (Connection c = stack.jdbc();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO users (is_active, two_factor_enabled, created_at, updated_at, email, password_hash, provider, role_type) "
                             + "VALUES (true, false, now(), now(), ?, ?, 'LOCAL', 'ADMIN')")) {
            ps.setString(1, adminEmail);
            ps.setString(2, new BCryptPasswordEncoder().encode(PASSWORD));
            assertEquals(1, ps.executeUpdate());
        }
    }

    /** Polls Mailpit until a mail to {@code to} with a subject starting with {@code subjectStart} arrives. */
    private String awaitMail(String to, String subjectStart) throws Exception {
        String query = URLEncoder.encode("to:" + to, StandardCharsets.UTF_8);
        StringBuilder seen = new StringBuilder();
        return await(() -> "mail '" + subjectStart + "' to " + to + ", subjects seen: " + seen, () -> {
            try {
                HttpResponse<String> list = http.send(HttpRequest.newBuilder(
                        URI.create(stack.mailpitUrl() + "/api/v1/search?query=" + query)).build(), HttpResponse.BodyHandlers.ofString());
                seen.setLength(0);
                for (JsonNode m : JSON.readTree(list.body()).path("messages")) {
                    seen.append('[').append(m.path("Subject").asText()).append(']');
                    if (m.path("Subject").asText().startsWith(subjectStart)) {
                        return http.send(HttpRequest.newBuilder(URI.create(
                                stack.mailpitUrl() + "/api/v1/message/" + m.path("ID").asText())).build(),
                                HttpResponse.BodyHandlers.ofString()).body();
                    }
                }
                return null;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static <T> T await(Supplier<String> what, Supplier<T> probe) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            T value = probe.get();
            if (value != null) {
                return value;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Timed out waiting for " + what.get());
    }
}
