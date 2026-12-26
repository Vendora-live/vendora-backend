package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.notification.internal.EventRetryJob;
import com.vendora.order.SubOrderStatusChanged;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.catalog.domain.Product;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Push messages end to end: which phone rings, with what, and what happens when Firebase says no. */
class PushIntegrationTest extends BaseIntegrationTest {

    private static final String SEND = "/v1/projects/vendora-test/messages:send";

    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationEventPublisher events;
    @Autowired EventRetryJob retryJob;
    @Autowired ThreadPoolTaskExecutor applicationTaskExecutor;

    private final ObjectMapper json = new ObjectMapper();
    private final String phone = "phone-" + uid();
    private User buyer;
    private Order master;
    private Order sub;

    @BeforeEach
    void setUp() {
        buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        master = createOrder(buyer, createAddress(buyer), null, OrderStatus.PAID);
        sub = createOrder(buyer, master.getAddress(), master, OrderStatus.PAID);
        answer(phone, okJson("{\"name\":\"projects/vendora-test/messages/1\"}"));
    }

    @AfterEach
    void awaitIdle() {
        await("listeners done", () -> applicationTaskExecutor.getActiveCount() == 0
                && applicationTaskExecutor.getQueueSize() == 0);
    }

    private static void await(String what, BooleanSupplier condition) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < deadline, "not reached: " + what);
            try {
                Thread.sleep(25);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static void answer(String installationId, com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder answer) {
        FIREBASE.stubFor(post(SEND).withRequestBody(containing(installationId)).willReturn(answer));
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder refusal(int status, String errorCode) {
        return aResponse().withStatus(status).withBody("""
                {"error":{"code":%d,"status":"X","details":[{"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError",
                "errorCode":"%s"}]}}""".formatted(status, errorCode));
    }

    private static List<LoggedRequest> pushesTo(String installationId) {
        return FIREBASE.findAll(postRequestedFor(urlEqualTo(SEND)).withRequestBody(containing(installationId)));
    }

    private ResponseEntity<String> call(HttpMethod method, String url, User as, String body) {
        HttpHeaders headers = as == null ? new HttpHeaders() : bearerHeaders(tokenFor(as));
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(url, method, new HttpEntity<>(body, headers), String.class);
    }

    private void register(User user, String installationId, String language) {
        assertEquals(200, call(HttpMethod.PUT, "/api/devices", user,
                "{\"installationId\":\"%s\",\"language\":\"%s\"}".formatted(installationId, language)).getStatusCode().value());
    }

    private void statusChanged(OrderStatus to) {
        new TransactionTemplate(txManager).executeWithoutResult(status -> events.publishEvent(
                SubOrderStatusChanged.of(sub.getId(), master.getId(), OrderStatus.PAID, to)));
        await("stored", () -> count("SELECT count(*) FROM notifications WHERE user_id = ? AND type = 'ORDER_" + to + "'") == 1);
        awaitIdle();
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class, buyer.getId());
    }

    private long phonesOfBuyer() {
        return count("SELECT count(*) FROM push_devices WHERE user_id = ?");
    }

    private void retry() {
        jdbc.update("UPDATE event_publication SET publication_date = now() - interval '3 minutes' "
                + "WHERE completion_date IS NULL AND listener_id = 'push.phone'");
        retryJob.retryIncomplete();
        awaitIdle();
    }

    @Test
    void everyPhoneOfTheUserRingsInItsOwnLanguage() throws Exception {
        String second = "phone-" + uid();
        answer(second, okJson("{}"));
        register(buyer, phone, "tr");
        register(buyer, second, "en");

        statusChanged(OrderStatus.SHIPPED);

        await("both", () -> pushesTo(phone).size() == 1 && pushesTo(second).size() == 1);
        LoggedRequest request = pushesTo(phone).get(0);
        assertEquals("Bearer firebase-token", request.getHeader("Authorization"));
        JsonNode message = json.readTree(request.getBodyAsString()).path("message");
        assertEquals(phone, message.path("fid").asText());
        assertEquals("Siparişiniz kargoya verildi", message.at("/notification/title").asText());
        assertEquals("#" + master.getId() + " numaralı siparişiniz yolda", message.at("/notification/body").asText());
        assertEquals("ORDER_SHIPPED", message.at("/data/type").asText());
        assertEquals(master.getId().toString(), message.at("/data/orderId").asText());
        assertEquals(buyer.getId().toString(), message.at("/data/userId").asText());
        assertTrue(message.at("/data/id").isTextual(), "Firebase refuses data that is not text");
        assertEquals("Your order has been shipped", json.readTree(pushesTo(second).get(0).getBodyAsString())
                .at("/message/notification/title").asText());
    }

    @Test
    void aPhoneHandedOnToSomeoneElseNoLongerRingsForTheFirstUser() {
        User next = createActiveUser(uid() + "@next.com", "pass", RoleType.INDIVIDUAL);
        register(buyer, phone, "tr");
        register(next, phone, "tr");

        statusChanged(OrderStatus.SHIPPED);

        assertEquals(0, phonesOfBuyer());
        assertEquals(0, pushesTo(phone).size());
    }

    @Test
    void aWaitingPushDoesNotReachTheNextOwnerOfThePhone() {
        answer(phone, aResponse().withStatus(503));
        register(buyer, phone, "tr");
        statusChanged(OrderStatus.SHIPPED);
        await("refused", () -> pushesTo(phone).size() == 1);

        register(createActiveUser(uid() + "@next.com", "pass", RoleType.INDIVIDUAL), phone, "tr");
        retry();

        assertEquals(1, pushesTo(phone).size());
    }

    @Test
    void afterSigningOutThePhoneStaysSilentAndNobodyElseCanSignItOut() {
        User stranger = createActiveUser(uid() + "@other.com", "pass", RoleType.INDIVIDUAL);
        register(buyer, phone, "tr");
        call(HttpMethod.DELETE, "/api/devices/" + phone, stranger, null);
        assertEquals(1, phonesOfBuyer());

        call(HttpMethod.DELETE, "/api/devices/" + phone, buyer, null);
        statusChanged(OrderStatus.SHIPPED);

        assertEquals(0, phonesOfBuyer());
        assertEquals(0, pushesTo(phone).size());
    }

    @Test
    void firebaseDownThenUpRingsOnlyThePhoneThatMissedIt() {
        String second = "phone-" + uid();
        answer(second, okJson("{}"));
        answer(phone, aResponse().withStatus(503));
        register(buyer, phone, "tr");
        register(buyer, second, "tr");
        statusChanged(OrderStatus.SHIPPED);
        await("both tried", () -> pushesTo(phone).size() == 1 && pushesTo(second).size() == 1);

        answer(phone, okJson("{}"));
        retry();
        await("again", () -> pushesTo(phone).size() == 2);
        retry();

        assertEquals(2, pushesTo(phone).size());
        assertEquals(1, pushesTo(second).size());
    }

    @Test
    void whatWasReadMeanwhileIsNotPushedLate() {
        answer(phone, aResponse().withStatus(503));
        register(buyer, phone, "tr");
        statusChanged(OrderStatus.SHIPPED);
        await("refused", () -> pushesTo(phone).size() == 1);

        call(HttpMethod.PUT, "/api/notifications/read-all", buyer, null);
        retry();

        assertEquals(1, pushesTo(phone).size());
    }

    @Test
    void aPhoneWithoutTheAppIsForgottenButAWrongProjectForgetsNobody() {
        register(buyer, phone, "tr");
        answer(phone, aResponse().withStatus(404).withBody("{\"error\":{\"code\":404,\"status\":\"NOT_FOUND\"}}"));
        statusChanged(OrderStatus.SHIPPED);
        await("sent", () -> pushesTo(phone).size() == 1);
        awaitIdle();
        assertEquals(1, phonesOfBuyer());

        answer(phone, refusal(404, "UNREGISTERED"));
        statusChanged(OrderStatus.DELIVERED);
        await("forgotten", () -> phonesOfBuyer() == 0);
    }

    @Test
    void aMessageFirebaseCannotReadIsNotRepeated() {
        answer(phone, refusal(400, "INVALID_ARGUMENT"));
        register(buyer, phone, "tr");
        statusChanged(OrderStatus.SHIPPED);
        await("sent", () -> pushesTo(phone).size() == 1);
        awaitIdle();

        retry();

        assertEquals(1, pushesTo(phone).size());
    }

    @Test
    void aCheaperFavouriteStaysInTheBell() {
        Store store = createStore(createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE));
        Product product = createProduct(store, new BigDecimal("100.00"));
        register(buyer, phone, "tr");
        call(HttpMethod.POST, "/api/wishlists", buyer, "{\"productId\":" + product.getId() + "}");

        call(HttpMethod.PUT, "/api/products/" + product.getId(), store.getOwner(), """
                {"storeId":%d,"name":"Kupa","sku":"%s","unitPrice":50,"stockQuantity":5}""".formatted(store.getId(), product.getSku()));

        await("stored", () -> count("SELECT count(*) FROM notifications WHERE user_id = ?") == 1);
        awaitIdle();
        assertEquals(0, count("SELECT count(*) FROM event_publication e JOIN push_devices d "
                + "ON (e.serialized_event::json ->> 'deviceId') = d.id::text WHERE d.user_id = ?"), "no push planned");
    }

    @Test
    void theApiNeedsAUserAndAKnownLanguage() {
        String body = "{\"installationId\":\"" + phone + "\",\"language\":\"tr\"}";
        assertEquals(401, call(HttpMethod.PUT, "/api/devices", null, body).getStatusCode().value());
        assertEquals(400, call(HttpMethod.PUT, "/api/devices", buyer, body.replace("tr", "xx")).getStatusCode().value());
        register(buyer, phone, "tr");
        register(buyer, phone, "en");
        assertEquals(1, phonesOfBuyer());
        assertFalse(jdbc.queryForList("SELECT language FROM push_devices WHERE installation_id = ?", String.class, phone).contains("tr"));
    }
}
