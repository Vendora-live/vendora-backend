package com.vendora.integration;

import com.vendora.account.domain.Address;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.checkout.CheckoutFacade;
import com.vendora.notification.SseEmitterService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.vendora.mail.internal.ResendEmailSender;
import com.vendora.notification.internal.DirectMailTransport;
import com.vendora.notification.internal.EventRetryJob;
import com.vendora.notification.internal.MailTransport;
import com.vendora.notification.internal.SnsMailTransport;
import com.vendora.notification.internal.SnsMailTransportTest;
import com.vendora.notification.internal.OutgoingMail;
import com.vendora.order.domain.Order;
import com.vendora.order.SubOrderStatusChanged;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.ExtraPaymentRefunded;
import com.vendora.payment.UnexpectedPaymentReceived;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.refund.RefundDecided;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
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
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okXml;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Order events end to end: written with the order (outbox), handled after commit, retried until the mail is out. */
class OrderEventsIntegrationTest extends BaseIntegrationTest {

    @Autowired CheckoutFacade checkoutFacade;
    @Autowired EventRetryJob retryJob;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationEventPublisher events;
    @Autowired ThreadPoolTaskExecutor applicationTaskExecutor;
    @MockBean SseEmitterService sse;

    /** Mails the provider accepted, in order. */
    private final List<OutgoingMail> delivered = new CopyOnWriteArrayList<>();
    private volatile boolean providerDown;

    private User buyer;
    private User seller;
    private Order master;
    private Order sub;

    @BeforeEach
    void setUp() {
        doAnswer(call -> {
            if (providerDown) throw new IllegalStateException("provider is down");
            delivered.add(call.getArgument(0));
            return null;
        }).when(mailTransport).send(any());

        buyer = createActiveUser(uid() + "@buyer.com", "pass", RoleType.INDIVIDUAL);
        buyer.setPreferredLanguage("tr");
        buyer = userRepository.save(buyer);
        seller = createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE);
        Store store = createStore(seller);
        Product product = createProduct(store, new BigDecimal("40.00"));
        Address address = createAddress(buyer);
        master = createOrder(buyer, address, null, OrderStatus.PENDING);
        sub = createOrder(buyer, address, master, OrderStatus.PENDING);
        sub.setStore(store);
        sub = orderRepository.save(sub);
        createOrderItem(sub, product, 2);
        createPendingPayment(master, "cs_" + uid());
    }

    /** Listeners still running would call the mocks while the next test stubs them. */
    @AfterEach
    void awaitIdle() {
        await("listeners done", () -> applicationTaskExecutor.getActiveCount() == 0 && applicationTaskExecutor.getQueueSize() == 0);
    }

    private void pay() {
        checkoutFacade.completePayment(master.getId(), paid(master.getId(), "cs_1", "pi_" + uid()));
    }

    private List<OutgoingMail> mailsTo(User user) {
        return delivered.stream().filter(m -> m.to().equals(user.getEmail())).toList();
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

    /** One row per listener. Matches on the order id inside the serialized event. */
    private List<Map<String, Object>> publications(String eventType) {
        return jdbc.queryForList("SELECT * FROM event_publication WHERE event_type LIKE ? "
                + "AND (serialized_event::json ->> 'masterOrderId') = ?", "%." + eventType, master.getId().toString());
    }

    private long open(String eventType) {
        return publications(eventType).stream().filter(p -> p.get("completion_date") == null).count();
    }

    private void makeOlder(Duration age) {
        jdbc.update("UPDATE event_publication SET publication_date = now() - make_interval(secs => ?) "
                + "WHERE (serialized_event::json ->> 'masterOrderId') = ?", (double) age.toSeconds(), master.getId().toString());
    }

    private void call(HttpMethod method, String url, User as, String body) {
        HttpHeaders headers = bearerHeaders(tokenFor(as));
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = restTemplate.exchange(url, method, new HttpEntity<>(body, headers), String.class);
        assertTrue(response.getStatusCode().is2xxSuccessful(), url + " -> " + response);
    }

    // ── outbox ────────────────────────────────────────────────────────────────

    @Test
    void rolledBackPaymentPublishesNothing() throws Exception {
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            pay();
            status.setRollbackOnly();
        });

        Thread.sleep(300);
        assertEquals(List.of(), publications("OrderPaid"));
        assertEquals(List.of(), delivered);
        assertEquals(OrderStatus.PENDING, orderRepository.findById(master.getId()).orElseThrow().getStatus());
    }

    @Test
    void committedPaymentLeavesOnePublicationPerListenerWithIdsOnly() {
        pay();

        await("all handled", () -> open("OrderPaid") == 0);
        List<Map<String, Object>> rows = publications("OrderPaid");
        assertEquals(rows.size(), rows.stream().map(r -> r.get("listener_id")).distinct().count());
        assertEquals(java.util.Set.of("mail.order-confirmation", "mail.store-new-order", "sse.new-order"),
                rows.stream().map(r -> (String) r.get("listener_id")).collect(java.util.stream.Collectors.toSet()));
        rows.forEach(r -> assertFalse(r.get("serialized_event").toString().contains("@"), "no address in the outbox"));
    }

    // ── mails ─────────────────────────────────────────────────────────────────

    @Test
    void paidOrderMailsTheBuyerAndTheStoreWithStableKeys() {
        pay();
        await("both mails", () -> delivered.size() == 2);

        OutgoingMail toBuyer = mailsTo(buyer).get(0);
        assertEquals("Siparişiniz Onaylandı #" + master.getId() + " - Vendora", toBuyer.subject());
        assertTrue(toBuyer.html().contains("Test Product") && toBuyer.html().contains("80,00 TL"));
        assertTrue(toBuyer.key().matches("[0-9a-f-]{36}:order-confirmation:" + buyer.getId()), toBuyer.key());

        OutgoingMail toStore = mailsTo(seller).get(0);
        assertTrue(toStore.subject().contains("#" + master.getId()));
        assertTrue(toStore.key().matches("[0-9a-f-]{36}:store-new-order:" + sub.getStore().getId()), toStore.key());
    }

    @Test
    void mailProviderDownThenUp() {
        providerDown = true;
        pay();
        assertEquals(OrderStatus.PAID, orderRepository.findById(master.getId()).orElseThrow().getStatus());
        await("both mails tried", () -> mockingDetails(mailTransport).getInvocations().size() >= 2);
        await("SSE handled, mails still open", () -> open("OrderPaid") == 2);

        providerDown = false;
        makeOlder(Duration.ofMinutes(3));
        retryJob.retryIncomplete();
        await("mails delivered by the retry", () -> open("OrderPaid") == 0);
        assertEquals(1, mailsTo(buyer).size());
        assertEquals(1, mailsTo(seller).size());

        retryJob.retryIncomplete();
        await("queue drained", () -> open("OrderPaid") == 0);
        assertEquals(2, delivered.size());
    }

    @Test
    void resendDownThenUp() {
        downThenUp(url -> new DirectMailTransport(new ResendEmailSender("info@test.local", "re_dummy", url, 5000)),
                "/emails", okJson("{\"id\":\"1\"}"),
                request -> request.getHeader("Idempotency-Key"));
    }

    @Test
    void topicDownThenUp() {
        downThenUp(url -> new SnsMailTransport(SnsMailTransportTest.client(url), SnsMailTransportTest.TOPIC, new ObjectMapper()),
                "/", okXml(SnsMailTransportTest.OK),
                request -> URLDecoder.decode(request.getBodyAsString(), StandardCharsets.UTF_8)
                        .replaceAll("(?s).*\"key\":\"([^\"]+)\".*", "$1"));
    }

    /** The real transport against a fake provider: 503 while the order is paid, then healthy. */
    private void downThenUp(Function<String, MailTransport> transport, String path, ResponseDefinitionBuilder healthy,
                            Function<LoggedRequest, String> key) {
        WireMockServer provider = new WireMockServer(options().dynamicPort());
        provider.start();
        try {
            MailTransport real = transport.apply(provider.baseUrl());
            doAnswer(call -> {
                real.send(call.getArgument(0));
                return null;
            }).when(mailTransport).send(any());
            provider.stubFor(post(path).willReturn(aResponse().withStatus(503)));

            pay();
            assertEquals(OrderStatus.PAID, orderRepository.findById(master.getId()).orElseThrow().getStatus());
            await("both mails refused", () -> provider.findAll(postRequestedFor(urlEqualTo(path))).size() == 2);
            await("mails stay open", () -> open("OrderPaid") == 2);
            List<String> refused = provider.findAll(postRequestedFor(urlEqualTo(path))).stream().map(key).sorted().toList();

            provider.resetAll();
            provider.stubFor(post(path).willReturn(healthy));
            makeOlder(Duration.ofMinutes(3));
            retryJob.retryIncomplete();

            await("mails delivered by the retry", () -> open("OrderPaid") == 0);
            List<String> accepted = provider.findAll(postRequestedFor(urlEqualTo(path))).stream().map(key).sorted().toList();
            assertEquals(2, accepted.size());
            assertEquals(refused, accepted, "a retry must carry the same key");
        } finally {
            provider.stop();
        }
    }

    @Test
    void oneRefusedStoreMailDoesNotHoldBackTheOtherStore() {
        User secondSeller = createActiveUser(uid() + "@seller2.com", "pass", RoleType.CORPORATE);
        Store secondStore = createStore(secondSeller);
        Order second = createOrder(buyer, createAddress(buyer), master, OrderStatus.PENDING);
        second.setStore(secondStore);
        orderRepository.save(second);
        doAnswer(call -> {
            OutgoingMail mail = call.getArgument(0);
            if (mail.to().equals(seller.getEmail())) throw new IllegalStateException("refused");
            delivered.add(mail);
            return null;
        }).when(mailTransport).send(any());

        pay();

        await("second store mailed", () -> mailsTo(secondSeller).size() == 1);
        await("only the store listener stays open", () -> open("OrderPaid") == 1);
    }

    @Test
    void eventsOlderThanADayAreNotSentAnymore() throws Exception {
        providerDown = true;
        pay();
        await("both mails tried", () -> mockingDetails(mailTransport).getInvocations().size() >= 2);
        await("open", () -> open("OrderPaid") == 2);
        providerDown = false;
        makeOlder(Duration.ofHours(25));

        retryJob.retryIncomplete();

        Thread.sleep(300);
        assertEquals(List.of(), delivered);
        assertEquals(2, open("OrderPaid"));
    }

    @Test
    void slowMailDoesNotSlowPayment() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(call -> release.await(20, TimeUnit.SECONDS)).when(mailTransport).send(any());
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(5), this::pay);
            assertEquals(OrderStatus.PAID, orderRepository.findById(master.getId()).orElseThrow().getStatus());
        } finally {
            release.countDown();
        }
    }

    @Test
    void noDatabaseConnectionIsHeldWhileAMailIsBeingSent() {
        List<Boolean> insideTransaction = new CopyOnWriteArrayList<>();
        doAnswer(call -> insideTransaction.add(
                org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()))
                .when(mailTransport).send(any());

        pay();

        await("both mails", () -> insideTransaction.size() == 2);
        assertEquals(List.of(false, false), insideTransaction);
    }

    @Test
    void buyerCancelMailsTheReasonInTheBuyersLanguageButATimeoutSendsNothing() throws Exception {
        paymentRepository.findByOrderId(master.getId()).ifPresent(paymentRepository::delete);
        checkoutFacade.cancelByBuyer(master.getId(), buyer.getId());
        await("cancel mail", () -> delivered.size() == 1);
        assertEquals("Siparişiniz İptal Edildi #" + master.getId() + " - Vendora", delivered.get(0).subject());
        assertTrue(delivered.get(0).html().contains("Neden: Kendi isteğiniz"));

        awaitIdle();
        setUp();
        delivered.clear();
        paymentRepository.findByOrderId(master.getId()).ifPresent(paymentRepository::delete);
        assertTrue(checkoutFacade.expireIfUnpaid(master.getId()));
        await("event handled", () -> !publications("OrderCancelled").isEmpty() && open("OrderCancelled") == 0);
        assertEquals(List.of(), delivered);
    }

    @Test
    void shipmentMailsAndLiveUpdatesCarryTheMasterOrderNumber() {
        pay();
        await("paid mails", () -> delivered.size() == 2);
        delivered.clear();
        User admin = createActiveUser(uid() + "@admin.com", "pass", RoleType.ADMIN);

        call(HttpMethod.POST, "/api/shipments/initialize", seller,
                "{\"childOrderId\":" + sub.getId() + ",\"warehouse\":\"W1\",\"mode\":\"STANDARD\"}");
        await("shipped mail", () -> delivered.size() == 1);
        Map<String, Object> shipment = jdbc.queryForMap("SELECT id, tracking_number FROM shipments WHERE order_id = ?", sub.getId());
        assertEquals("Siparişiniz Kargoya Verildi! #" + master.getId() + " - Vendora", delivered.get(0).subject());
        assertTrue(delivered.get(0).html().contains(shipment.get("tracking_number").toString()));
        assertTrue(delivered.get(0).html().contains("Kadikoy / Istanbul"));
        assertFalse(delivered.get(0).html().contains("5551234567"), "no phone in a mail");
        assertFalse(delivered.get(0).html().contains("Test Street"), "no full address in a mail");

        call(HttpMethod.PUT, "/api/shipments/" + shipment.get("id") + "/status?newStatus=DELIVERED", admin, null);
        await("delivered mail", () -> delivered.size() == 2);
        assertEquals("Siparişiniz Teslim Edildi #" + master.getId() + " - Vendora", delivered.get(1).subject());

        verify(sse, timeout(5000)).sendToUser(eq(buyer.getId()), eq("notification"), contains("ORDER_SHIPPED"));
        verify(sse, timeout(5000)).sendToUser(eq(buyer.getId()), eq("notification"), contains("ORDER_DELIVERED"));
    }

    @Test
    void sellerHearsAboutANewOrderOnlyWhenItIsPaid() {
        verify(sse, never()).sendToUser(eq(seller.getId()), any(), any());

        pay();

        verify(sse, timeout(5000)).sendToUser(eq(seller.getId()), eq("notification"), contains("NEW_ORDER"));
    }

    @Test
    void aPackageMailShowsOnlyWhatIsInThatPackage() {
        Store other = createStore(createActiveUser(uid() + "@seller2.com", "pass", RoleType.CORPORATE));
        Product elsewhere = createProduct(other, new BigDecimal("7.00"));
        jdbc.update("UPDATE products SET name = 'Other Package' WHERE id = ?", elsewhere.getId());
        Order second = createOrder(buyer, master.getAddress(), master, OrderStatus.PENDING);
        second.setStore(other);
        createOrderItem(orderRepository.save(second), elsewhere, 1);

        for (OrderStatus to : List.of(OrderStatus.SHIPPED, OrderStatus.DELIVERED)) {
            jdbc.update("INSERT INTO shipments (order_id, tracking_number, status, created_at) SELECT ?, ?, 1, now() "
                    + "WHERE NOT EXISTS (SELECT 1 FROM shipments WHERE order_id = ?)", sub.getId(), "TRK" + uid(), sub.getId());
            delivered.clear();
            publish(SubOrderStatusChanged.of(sub.getId(), master.getId(), OrderStatus.PAID, to));
            await(to + " mail", () -> delivered.size() == 1);

            assertTrue(delivered.get(0).html().contains("Test Product"));
            assertFalse(delivered.get(0).html().contains("Other Package"));
        }
    }

    private void publish(Object event) {
        new TransactionTemplate(txManager).executeWithoutResult(status -> events.publishEvent(event));
    }

    private com.vendora.refund.domain.RefundRequest refundRequest() {
        jdbc.update("UPDATE orders SET status = 'DELIVERED' WHERE id = ?", sub.getId());
        com.vendora.refund.domain.RefundRequest request = new com.vendora.refund.domain.RefundRequest();
        request.setUser(buyer);
        request.setSubOrder(sub);
        request.setOrderItem(em.createQuery("SELECT i FROM OrderItem i WHERE i.order.id = :id",
                com.vendora.order.domain.OrderItem.class).setParameter("id", sub.getId()).getSingleResult());
        request.setReason("broken");
        request.setRefundAmount(new BigDecimal("12.50"));
        request.setStatus(com.vendora.refund.domain.RefundRequestStatus.PENDING);
        return refundRequestRepository.save(request);
    }

    @Test
    void refundDecisionReachesTheBuyer() {
        com.vendora.refund.domain.RefundRequest request = refundRequest();

        call(HttpMethod.PATCH, "/api/refunds/" + request.getId() + "/reject?storeId=" + sub.getStore().getId(), seller,
                "{\"rejectionReason\":\"Etiketi koparılmış\"}");

        verify(sse, timeout(5000)).sendToUser(eq(buyer.getId()), eq("notification"), contains("REFUND_REJECTED"));
        await("rejection mail", () -> delivered.size() == 1);
        assertEquals(buyer.getEmail(), delivered.get(0).to());
        assertEquals("İade Talebiniz Reddedildi #" + master.getId() + " - Vendora", delivered.get(0).subject());
        assertTrue(delivered.get(0).html().contains("Etiketi koparılmış"));
        assertTrue(delivered.get(0).html().contains("Test Product"));
    }

    @Test
    void anApprovedRefundMailsTheAmount() {
        com.vendora.refund.domain.RefundRequest request = refundRequest();

        publish(RefundDecided.of(request.getId(), com.vendora.refund.domain.RefundRequestStatus.REFUNDED));

        await("approval mail", () -> delivered.size() == 1);
        assertEquals(buyer.getEmail(), delivered.get(0).to());
        assertEquals("İadeniz Onaylandı #" + master.getId() + " - Vendora", delivered.get(0).subject());
        assertTrue(delivered.get(0).html().contains("12,50 TL"));
        assertTrue(delivered.get(0).key().endsWith(":refund-decision:" + buyer.getId()));
    }

    @Test
    void anExtraPaymentReportedAgainSendsOneMail() {
        UnexpectedPaymentReceived payment = new UnexpectedPaymentReceived(java.util.UUID.randomUUID(), java.time.Instant.now(),
                master.getId(), PaymentProvider.STRIPE, "pi_" + uid(), new BigDecimal("55.00"));

        for (int i = 1; i <= 2; i++) {
            int handled = i;
            publish(ExtraPaymentRefunded.of(payment));
            await("handled", () -> publications("ExtraPaymentRefunded").stream()
                    .filter(p -> p.get("listener_id").equals("mail.extra-payment") && p.get("completion_date") != null).count() == handled);
        }

        assertEquals(1, delivered.size());
        assertEquals("Fazla Ödemeniz İade Edildi #" + master.getId() + " - Vendora", delivered.get(0).subject());
        assertTrue(delivered.get(0).html().contains("55,00 TL"));
    }

    @Test
    void anExtraPaymentMailThatFailedIsTriedAgain() {
        UnexpectedPaymentReceived payment = new UnexpectedPaymentReceived(java.util.UUID.randomUUID(), java.time.Instant.now(),
                master.getId(), PaymentProvider.STRIPE, "pi_" + uid(), new BigDecimal("55.00"));
        providerDown = true;
        publish(ExtraPaymentRefunded.of(payment));
        await("tried", () -> !mockingDetails(mailTransport).getInvocations().isEmpty());
        awaitIdle();
        providerDown = false;
        makeOlder(Duration.ofMinutes(3));

        retryJob.retryIncomplete();

        await("closed", () -> open("ExtraPaymentRefunded") == 0);
        assertEquals(1, delivered.size());
    }

    @Test
    void anOrderDeletedInTheMeantimeEndsTheEventQuietly() {
        providerDown = true;
        pay();
        await("both mails tried", () -> mockingDetails(mailTransport).getInvocations().size() >= 2);
        await("open", () -> open("OrderPaid") == 2);
        paymentRepository.findByOrderId(master.getId()).ifPresent(paymentRepository::delete);
        jdbc.update("DELETE FROM order_items WHERE order_id = ?", sub.getId());
        jdbc.update("DELETE FROM orders WHERE id = ?", sub.getId());
        jdbc.update("DELETE FROM orders WHERE id = ?", master.getId());
        makeOlder(Duration.ofMinutes(3));

        retryJob.retryIncomplete();

        await("closed without a mail", () -> open("OrderPaid") == 0);
        assertEquals(List.of(), delivered);
    }
}
