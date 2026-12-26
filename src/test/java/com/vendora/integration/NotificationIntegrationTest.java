package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.checkout.CheckoutFacade;
import com.vendora.notification.internal.NotificationSender;
import com.vendora.order.SubOrderStatusChanged;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** The bell: what is stored, who sees it, what counts as read, and how open screens hear about it. */
@ExtendWith(OutputCaptureExtension.class)
class NotificationIntegrationTest extends BaseIntegrationTest {

    @Autowired CheckoutFacade checkoutFacade;
    @Autowired JdbcTemplate jdbc;
    @Autowired ThreadPoolTaskExecutor applicationTaskExecutor;
    @Autowired ApplicationEventPublisher events;
    @Autowired NotificationSender sender;
    @Autowired StringRedisTemplate redis;
    @LocalServerPort int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<Tab> tabs = new ArrayList<>();

    private User buyer;
    private User seller;
    private Store store;
    private Product product;
    private Order master;
    private Order sub;

    @BeforeEach
    void setUp() {
        buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        store = createStore(seller);
        product = createProduct(store, new BigDecimal("100.00"));
        master = createOrder(buyer, createAddress(buyer), null, OrderStatus.PENDING);
        sub = createOrder(buyer, master.getAddress(), master, OrderStatus.PENDING);
        sub.setStore(store);
        sub = orderRepository.save(sub);
        createPendingPayment(master, "cs_" + uid());
    }

    @AfterEach
    void closeTabs() {
        tabs.forEach(Tab::close);
        awaitIdle();
    }

    // ── helpers ──

    private void awaitIdle() {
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

    private JsonNode call(HttpMethod method, String url, User as, String body) {
        HttpHeaders headers = bearerHeaders(tokenFor(as));
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<JsonNode> response = restTemplate.exchange(url, method, new HttpEntity<>(body, headers), JsonNode.class);
        assertTrue(response.getStatusCode().is2xxSuccessful(), url + " -> " + response);
        return response.getBody().path("payload");
    }

    private JsonNode bell(User user) {
        return call(HttpMethod.GET, "/api/notifications?pageNumber=0&pageSize=20", user, null).path("content");
    }

    private long unread(User user) {
        return call(HttpMethod.GET, "/api/notifications/unread-count", user, null).asLong();
    }

    private void statusChanged(OrderStatus to) {
        new TransactionTemplate(txManager).executeWithoutResult(status -> events.publishEvent(
                SubOrderStatusChanged.of(sub.getId(), master.getId(), OrderStatus.PAID, to)));
    }

    private void favorite(User user, Product favorite) {
        call(HttpMethod.POST, "/api/wishlists", user, "{\"productId\":" + favorite.getId() + "}");
    }

    private void setPrice(String price, int stock) {
        call(HttpMethod.PUT, "/api/products/" + product.getId(), seller, """
                {"storeId":%d,"name":"Kupa","sku":"%s","unitPrice":%s,"stockQuantity":%d}"""
                .formatted(store.getId(), product.getSku(), price, stock));
        awaitIdle();
    }

    /** One browser tab: a real connection, read in the background. */
    private final class Tab {
        private final InputStream stream;
        private final StringBuffer text = new StringBuffer();
        private volatile boolean ended;

        Tab(User user) throws Exception {
            HttpResponse<InputStream> response = http.send(HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/api/notifications/stream"))
                    .header("Authorization", "Bearer " + tokenFor(user)).build(), HttpResponse.BodyHandlers.ofInputStream());
            assertEquals(200, response.statusCode());
            stream = response.body();
            tabs.add(this);
            Thread reader = new Thread(() -> {
                try {
                    byte[] buffer = new byte[4096];
                    for (int n; (n = stream.read(buffer)) > 0; ) {
                        text.append(new String(buffer, 0, n, StandardCharsets.UTF_8));
                    }
                } catch (Exception closed) {
                    // the test closed the tab
                } finally {
                    ended = true;
                }
            });
            reader.setDaemon(true);
            reader.start();
            await("connected", () -> text.length() > 0);
        }

        boolean heard(String what) {
            return text.toString().contains(what);
        }

        void close() {
            try {
                stream.close();
            } catch (Exception ignored) {
                // already closed
            }
        }
    }

    // ── what is stored ──

    @Test
    void aPaidOrderIsWaitingInTheSellersBellWithTheNumberTheSellerKnows() {
        checkoutFacade.completePayment(master.getId(), paid(master.getId(), "cs_1", "pi_" + uid()));
        await("stored", () -> unread(seller) == 1);

        JsonNode entry = bell(seller).get(0);
        assertEquals("NEW_ORDER", entry.path("type").asText());
        assertEquals(sub.getId(), entry.path("orderId").asLong());
        assertTrue(entry.path("readAt").isNull());
        assertTrue(entry.path("createdAt").asText().endsWith("Z"), "clients in any time zone: " + entry);
        assertEquals(0, bell(buyer).size());
    }

    @Test
    void shippedAndDeliveredAreSeparateEntriesNewestFirstWithTheMasterNumber() {
        statusChanged(OrderStatus.SHIPPED);
        await("shipped", () -> unread(buyer) == 1);
        statusChanged(OrderStatus.DELIVERED);
        await("delivered", () -> unread(buyer) == 2);

        JsonNode entries = bell(buyer);
        assertEquals("ORDER_DELIVERED", entries.get(0).path("type").asText());
        assertEquals("ORDER_SHIPPED", entries.get(1).path("type").asText());
        assertEquals(master.getId(), entries.get(0).path("orderId").asLong());
    }

    @Test
    void theSameEventHandledTwiceIsStoredOnce() {
        SubOrderStatusChanged event = SubOrderStatusChanged.of(sub.getId(), master.getId(), OrderStatus.PAID, OrderStatus.SHIPPED);
        for (int i = 0; i < 2; i++) {
            new TransactionTemplate(txManager).executeWithoutResult(status -> events.publishEvent(event));
            await("stored", () -> unread(buyer) == 1);
            awaitIdle();
        }

        assertEquals(1, bell(buyer).size());
    }

    @Test
    void aSecondPaymentIsRefundedAndTheBuyerToldOnceHoweverOftenItIsReported() {
        checkoutFacade.completePayment(master.getId(), paid(master.getId(), "cs_1", "pi_" + uid()));
        String extra = "pi_" + uid();
        STRIPE.stubFor(WireMock.post("/v1/refunds").withRequestBody(WireMock.containing(extra))
                .willReturn(WireMock.okJson("{\"id\":\"re_1\",\"object\":\"refund\",\"status\":\"succeeded\"}")));

        for (int i = 0; i < 2; i++) {
            checkoutFacade.completePayment(master.getId(),
                    new PaidInfo(PaymentProvider.STRIPE, "cs_2", extra, new BigDecimal("100.00"), "TRY"));
            await("told", () -> unread(buyer) == 1);
            awaitIdle();
        }

        JsonNode entries = bell(buyer);
        assertEquals(1, entries.size());
        assertEquals("EXTRA_PAYMENT_REFUNDED", entries.get(0).path("type").asText());
        assertEquals(master.getId(), entries.get(0).path("orderId").asLong());
        assertEquals(100.0, entries.get(0).path("data").path("amount").asDouble());
    }

    @Test
    void aRefusedExtraRefundPromisesTheBuyerNothing() {
        checkoutFacade.completePayment(master.getId(), paid(master.getId(), "cs_1", "pi_" + uid()));
        String extra = "pi_" + uid();
        STRIPE.stubFor(WireMock.post("/v1/refunds").withRequestBody(WireMock.containing(extra)).willReturn(WireMock.aResponse()
                .withStatus(400).withBody("{\"error\":{\"type\":\"invalid_request_error\",\"message\":\"no\"}}")));

        checkoutFacade.completePayment(master.getId(),
                new PaidInfo(PaymentProvider.STRIPE, "cs_2", extra, new BigDecimal("100.00"), "TRY"));
        await("asked", () -> !STRIPE.findAll(WireMock.postRequestedFor(WireMock.urlEqualTo("/v1/refunds"))
                .withRequestBody(WireMock.containing(extra))).isEmpty());
        awaitIdle();

        assertEquals(0, bell(buyer).size());
        org.mockito.Mockito.verify(mailTransport, org.mockito.Mockito.never()).send(org.mockito.ArgumentMatchers.argThat(mail -> mail.key().contains(":extra-payment:")));
    }

    // ── read state ──

    @Test
    void readIsRememberedAndOneReadLeavesTheOthersUnread() {
        statusChanged(OrderStatus.SHIPPED);
        statusChanged(OrderStatus.DELIVERED);
        await("both", () -> unread(buyer) == 2);
        long id = bell(buyer).get(1).path("id").asLong();

        call(HttpMethod.PUT, "/api/notifications/" + id + "/read", buyer, null);

        assertEquals(1, unread(buyer));
        String readAt = bell(buyer).get(1).path("readAt").asText();
        assertTrue(readAt.endsWith("Z"), readAt);
        assertTrue(bell(buyer).get(0).path("readAt").isNull());

        call(HttpMethod.PUT, "/api/notifications/" + id + "/read", buyer, null);
        assertEquals(readAt, bell(buyer).get(1).path("readAt").asText(), "the first time counts");
    }

    @Test
    void nobodyCanSeeOrReadSomeoneElsesNotifications() {
        statusChanged(OrderStatus.SHIPPED);
        await("stored", () -> unread(buyer) == 1);
        long id = bell(buyer).get(0).path("id").asLong();

        call(HttpMethod.PUT, "/api/notifications/" + id + "/read", seller, null);
        call(HttpMethod.PUT, "/api/notifications/read-all", seller, null);

        assertEquals(0, bell(seller).size());
        assertEquals(1, unread(buyer));
        assertEquals(401, restTemplate.getForEntity("/api/notifications", String.class).getStatusCode().value());
    }

    @Test
    void readAllClearsTheCounterOnEveryOpenTab() throws Exception {
        statusChanged(OrderStatus.SHIPPED);
        statusChanged(OrderStatus.DELIVERED);
        await("both", () -> unread(buyer) == 2);
        Tab otherTab = new Tab(buyer);

        call(HttpMethod.PUT, "/api/notifications/read-all", buyer, null);

        assertEquals(0, unread(buyer));
        await("other tab told", () -> otherTab.heard("event:notifications-read"));
    }

    @Test
    void aListWithoutPageSizeStillAnswers() {
        assertEquals(0, call(HttpMethod.GET, "/api/notifications", buyer, null).path("content").size());
    }

    @Test
    void entriesOlderThanNinetyDaysAreDeletedAndADeletedUserTakesTheirsAlong() {
        statusChanged(OrderStatus.SHIPPED);
        statusChanged(OrderStatus.DELIVERED);
        await("both", () -> unread(buyer) == 2);
        awaitIdle();
        jdbc.update("UPDATE notifications SET created_at = now() - interval '91 days' WHERE user_id = ? AND type = 'ORDER_SHIPPED'", buyer.getId());

        sender.deleteOld();

        assertEquals(1, bell(buyer).size());
        paymentRepository.findByOrderId(master.getId()).ifPresent(paymentRepository::delete);
        call(HttpMethod.DELETE, "/api/users/" + buyer.getId(), createActiveUser(uid() + "@admin.com", "pass", RoleType.ADMIN), null);
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class, buyer.getId()));
    }

    // ── live ──

    @Test
    void bothTabsHearItAndNobodyElseDoes() throws Exception {
        Tab first = new Tab(buyer);
        Tab second = new Tab(buyer);
        Tab stranger = new Tab(seller);

        statusChanged(OrderStatus.SHIPPED);

        await("both tabs", () -> first.heard("ORDER_SHIPPED") && second.heard("ORDER_SHIPPED"));
        assertTrue(first.heard("event:notification"));
        assertFalse(stranger.heard("ORDER_SHIPPED"));
    }

    @Test
    void aMessageFromAnotherBackendInstanceReachesTheTabsOfThisOne() throws Exception {
        Tab tab = new Tab(buyer);
        String message = "{\"userId\":" + buyer.getId() + ",\"event\":\"notification\",\"data\":\"from-elsewhere\"}";

        await("listening", () -> redis.convertAndSend("live-updates", message) > 0);

        await("heard", () -> tab.heard("data:from-elsewhere"));
    }

    @Test
    void closingTheFirstTabKeepsTheSecond() throws Exception {
        Tab first = new Tab(buyer);
        Tab second = new Tab(buyer);
        first.close();

        statusChanged(OrderStatus.SHIPPED);
        statusChanged(OrderStatus.DELIVERED);

        await("second tab", () -> second.heard("ORDER_SHIPPED") && second.heard("ORDER_DELIVERED"));
    }

    @Test
    void aConnectionTheServerEndsLeavesNoErrorInTheLog(CapturedOutput output) throws Exception {
        Tab oldest = new Tab(buyer);
        for (int i = 0; i < 10; i++) {
            new Tab(buyer);
        }

        await("oldest closed", () -> oldest.ended);
        Thread.sleep(300);
        assertFalse(output.getAll().contains("AuthorizationDeniedException"), "async dispatch must not be denied");
    }

    @Test
    void aTabThatIsClosedLeavesNoErrorInTheLog(CapturedOutput output) throws Exception {
        Tab tab = new Tab(buyer);
        tab.close();

        String message = "{\"userId\":" + buyer.getId() + ",\"event\":\"notification\",\"data\":\"late\"}";
        for (int i = 0; i < 5; i++) { // the first write after a close can still succeed
            redis.convertAndSend("live-updates", message);
            Thread.sleep(200);
        }

        assertFalse(output.getAll().contains("threw exception"), "a closed tab is not an error");
    }

    // ── favourites ──

    @Test
    void aRealPriceDropTellsWhoeverLikesTheProduct() {
        User other = createActiveUser(uid() + "@other.com", "pass", RoleType.INDIVIDUAL);
        favorite(buyer, product);

        setPrice("80.00", 5);

        JsonNode entry = bell(buyer).get(0);
        assertEquals("FAVORITE_PRICE_DROPPED", entry.path("type").asText());
        assertEquals(product.getId(), entry.path("productId").asLong());
        assertEquals("Kupa", entry.path("data").path("productName").asText());
        assertEquals(100.0, entry.path("data").path("oldPrice").asDouble());
        assertEquals(80.0, entry.path("data").path("newPrice").asDouble());
        assertEquals(0, bell(other).size());
    }

    @Test
    void smallDropsRisesAndSoldOutProductsStaySilent() {
        favorite(buyer, product);

        setPrice("95.01", 5);
        setPrice("120.00", 5);
        setPrice("60.00", 0);

        assertEquals(0, bell(buyer).size());
    }

    @Test
    void theSameProductIsAnnouncedAtMostOnceAWeek() {
        favorite(buyer, product);
        setPrice("80.00", 5);
        setPrice("100.00", 5);
        setPrice("80.00", 5);
        assertEquals(1, bell(buyer).size());

        jdbc.update("UPDATE notifications SET created_at = now() - interval '8 days' WHERE user_id = ?", buyer.getId());
        setPrice("50.00", 5);

        assertEquals(2, bell(buyer).size());
    }
}
