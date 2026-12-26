package com.vendora.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.vendora.payment.PaidInfo;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.order.domain.OrderTestStates;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.User;
import com.vendora.cart.domain.Cart;
import com.vendora.catalog.domain.Product;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.payment.domain.Payment;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.RoleType;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentMethod;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.account.internal.AddressRepository;
import com.vendora.account.internal.UserRepository;
import com.vendora.cart.internal.CartRepository;
import com.vendora.catalog.internal.ProductRepository;
import com.vendora.order.internal.OrderRepository;
import com.vendora.payment.internal.PaymentRepository;
import com.vendora.refund.internal.RefundRequestRepository;
import com.vendora.store.internal.StoreRepository;
import com.vendora.account.security.JwtService;
import com.vendora.account.internal.AccountMailer;
import com.vendora.notification.internal.MailTransport;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import com.vendora.VendoraBackendApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

/**
 * Singleton container pattern: containers start once per JVM and are reused
 * across all test classes, so the Spring ApplicationContext is cached correctly.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT, classes = VendoraBackendApplication.class)
@ActiveProfiles("integration-test")
public abstract class BaseIntegrationTest {

    // Containers start once and live for the entire test run
    static final PostgreSQLContainer<?> POSTGRES;
    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS;

    static {
        POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("vendora_test")
                .withUsername("test")
                .withPassword("test")
                // Each cached Spring context holds a Hikari pool of 20; the default limit of 100 runs out after 5 contexts.
                // withCommand replaces Testcontainers' default command, so fsync=off is kept explicitly.
                .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=300");
        POSTGRES.start();

        REDIS = new GenericContainer<>("redis:7-alpine")
                .withExposedPorts(6379);
        REDIS.start();
    }

    /** Plays Stripe for every test; stub by unique ids, nothing is reset between tests. */
    protected static final WireMockServer STRIPE = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    /** Plays iyzico, same rules. */
    protected static final WireMockServer IYZICO = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    /** Plays Firebase and Google's sign-in for it, same rules. */
    protected static final WireMockServer FIREBASE = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        STRIPE.start();
        IYZICO.start();
        FIREBASE.start();
        FIREBASE.stubFor(WireMock.post("/token").willReturn(WireMock.okJson(
                "{\"access_token\":\"firebase-token\",\"expires_in\":3600,\"token_type\":\"Bearer\"}")));
    }

    @DynamicPropertySource
    static void dynamicProperties(DynamicPropertyRegistry registry) {
        registry.add("stripe.api-base", STRIPE::baseUrl);
        registry.add("iyzico.base-url", IYZICO::baseUrl);
        registry.add("firebase.base-url", FIREBASE::baseUrl);
        registry.add("firebase.credentials", BaseIntegrationTest::firebaseKey);
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    /** A key like the one Firebase hands out, made up here and known to nobody. */
    private static String firebaseKey() {
        try {
            KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
            rsa.initialize(2048);
            String pem = "-----BEGIN PRIVATE KEY-----\\n"
                    + Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded())
                    + "\\n-----END PRIVATE KEY-----\\n";
            String file = """
                    {"type":"service_account","project_id":"vendora-test","private_key_id":"1","private_key":"%s",
                     "client_email":"push@vendora-test.iam","client_id":"1","token_uri":"%s/token"}""".formatted(pem, FIREBASE.baseUrl());
            return "base64:" + Base64.getEncoder().encodeToString(file.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    @MockBean
    protected MailTransport mailTransport;

    @MockBean
    protected AccountMailer accountMailer;

    @Autowired
    protected TestRestTemplate restTemplate;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected CartRepository cartRepository;

    @Autowired
    protected StoreRepository storeRepository;

    @Autowired
    protected ProductRepository productRepository;

    @Autowired
    protected AddressRepository addressRepository;

    @Autowired
    protected OrderRepository orderRepository;

    @Autowired
    protected PaymentRepository paymentRepository;

    @Autowired
    protected RefundRequestRepository refundRequestRepository;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @PersistenceContext
    protected EntityManager em;

    @Autowired
    protected PlatformTransactionManager txManager;

    // ── helpers ───────────────────────────────────────────────────────────────

    protected static String uid() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    protected User createActiveUser(String email, String password, RoleType role) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRoleType(role);
        user.setActive(true);
        user = userRepository.save(user);

        Cart cart = new Cart();
        cart.setUser(user);
        cart.setTotalPrice(java.math.BigDecimal.ZERO);
        cartRepository.save(cart);

        return user;
    }

    protected Store createStore(User owner) {
        Store store = new Store();
        store.setName("Test Store " + uid());
        store.setStatus("ACTIVE");
        store.setOwner(owner);
        return storeRepository.save(store);
    }

    protected Product createProduct(Store store, BigDecimal price) {
        Product product = new Product();
        product.setName("Test Product");
        product.setSku("SKU-" + uid());
        product.setUnitPrice(price);
        product.setStockQuantity(100);
        product.setStore(store);
        return productRepository.save(product);
    }

    protected Address createAddress(User user) {
        Address address = new Address();
        address.setUser(user);
        address.setCity("Istanbul");
        address.setDistrict("Kadikoy");
        address.setFullAddress("Test Street 1");
        address.setPhoneNumber("5551234567");
        address.setZipCode("34710");
        return addressRepository.save(address);
    }

    protected Order createOrder(User user, Address address, Order parent, OrderStatus status) {
        Order order = new Order();
        order.setUser(user);
        order.setAddress(address);
        OrderTestStates.withStatus(order, status);
        order.setGrandTotal(new BigDecimal("100.00"));
        order.setSubtotal(new BigDecimal("100.00"));
        order.setShippingCost(BigDecimal.ZERO);
        order.setOrderDate(LocalDateTime.now());
        order.setDiscountAmount(BigDecimal.ZERO);
        if (parent != null) {
            order.setParentOrder(parent);
        }
        return orderRepository.save(order);
    }

    protected Order createDeliveredSubOrder(User user, Address address, Order parent, Store store,
                                            LocalDateTime deliveredAt) {
        Order sub = createOrder(user, address, parent, OrderStatus.DELIVERED);
        sub.setStore(store);
        sub.setDeliveredAt(deliveredAt);
        return orderRepository.save(sub);
    }

    /**
     * Persists an OrderItem via EntityManager inside a transaction so the
     * generated ID is accessible on the returned (detached) object.
     */
    protected OrderItem createOrderItem(Order order, Product product, int quantity) {
        return new TransactionTemplate(txManager).execute(status -> {
            OrderItem item = new OrderItem();
            item.setProduct(em.getReference(Product.class, product.getId()));
            item.setOrder(em.getReference(Order.class, order.getId()));
            item.setQuantity(quantity);
            item.setPrice(product.getUnitPrice());
            em.persist(item);
            em.flush();
            return item;
        });
    }

    protected Payment createPendingPayment(Order order, String sessionId) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getGrandTotal());
        payment.setPaymentMethod(PaymentMethod.CREDIT_CARD);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTransactionKey(sessionId);
        return paymentRepository.save(payment);
    }

    protected Payment createSuccessfulPayment(Order order, String sessionId, String paymentIntentId) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getGrandTotal());
        payment.setPaymentMethod(PaymentMethod.CREDIT_CARD);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTransactionKey(sessionId);
        payment.setPaymentIntentId(paymentIntentId);
        return paymentRepository.save(payment);
    }

    /** What Stripe answers when asked about this intent; every test order costs 100.00. */
    protected static void stubIntent(String intentId, String status) {
        STRIPE.stubFor(WireMock.get("/v1/payment_intents/" + intentId).willReturn(WireMock.okJson("""
                {"id":"%s","object":"payment_intent","status":"%s","amount":10000,"amount_received":10000,
                 "currency":"try","client_secret":"%s_secret"}""".formatted(intentId, status, intentId))));
    }

    /** The provider reports the full price of the order as paid. */
    protected PaidInfo paid(Long orderId, String transactionKey, String chargeRef) {
        return new PaidInfo(PaymentProvider.STRIPE, transactionKey, chargeRef,
                orderRepository.findById(orderId).orElseThrow().getGrandTotal(), "TRY");
    }

    protected String tokenFor(User user) {
        return jwtService.generateAccessToken(user);
    }

    protected HttpHeaders bearerHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
