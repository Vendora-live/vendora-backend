package com.vendora.e2e;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.testcontainers.Testcontainers;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Real stack for the smoke test: the backend runs from the repo's own Dockerfile image next to
 * Postgres, Redis and Mailpit; WireMock (in the test JVM) plays Stripe. Everything gets dummy values.
 */
final class E2EStack implements AutoCloseable {

    static final String WEBHOOK_SECRET = "whsec_e2e_dummy_secret";
    static final Path OUT_DIR = Path.of("target", "e2e");

    private final String imageTag = "vendora-backend-e2e:" + UUID.randomUUID().toString().substring(0, 8);
    private final Network network = Network.newNetwork();
    private final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withNetwork(network).withNetworkAliases("postgres")
            .withDatabaseName("vendora_e2e").withUsername("e2e").withPassword("e2e-dummy-pass");
    private final GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
            .withNetwork(network).withNetworkAliases("redis");
    private final GenericContainer<?> mailpit = new GenericContainer<>("axllent/mailpit:v1.34.1")
            .withNetwork(network).withNetworkAliases("mailpit").withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/api/v1/info").forPort(8025));
    private final WireMockServer stripe = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    private GenericContainer<?> backend;
    private Writer logWriter;

    private E2EStack() {
    }

    static E2EStack start() throws Exception {
        Files.createDirectories(OUT_DIR);
        E2EStack stack = new E2EStack();
        try {
            stack.startAll();
        } catch (Throwable t) {
            stack.close();
            throw t;
        }
        return stack;
    }

    private void startAll() throws Exception {
        stripe.start();
        // host.testcontainers.internal works on Docker Desktop and on Linux CI alike
        Testcontainers.exposeHostPorts(stripe.port());
        postgres.start();
        redis.start();
        mailpit.start();
        buildImage();

        // streamed to a file, so the log survives a failed start and CI can upload it
        Writer log = Files.newBufferedWriter(OUT_DIR.resolve("backend.log"));
        logWriter = log;
        backend = new GenericContainer<>(imageTag)
                .withLogConsumer(frame -> {
                    try {
                        log.write(frame.getUtf8String());
                        log.flush();
                    } catch (IOException ignored) {
                        // log capture must never fail the test
                    }
                })
                .withNetwork(network).withNetworkAliases("backend")
                .withExposedPorts(8080)
                .withEnv(backendEnv())
                .waitingFor(Wait.forHttp("/v3/api-docs").forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(3)));
        backend.start();
    }

    private Map<String, String> backendEnv() {
        return Map.ofEntries(
                // profile dev = SmtpEmailSender (Mailpit); the default ResendEmailSender is not exercised here
                Map.entry("SPRING_PROFILES_ACTIVE", "dev"),
                Map.entry("MAIL_SMTP_HOST", "mailpit"),
                Map.entry("MAIL_SMTP_PORT", "1025"),
                Map.entry("DB_URL", "jdbc:postgresql://postgres:5432/vendora_e2e"),
                Map.entry("DB_USERNAME", "e2e"),
                Map.entry("DB_PASS", "e2e-dummy-pass"),
                Map.entry("REDIS_HOST", "redis"),
                Map.entry("REDIS_PORT", "6379"),
                Map.entry("REDIS_PASSWORD", ""),
                Map.entry("JWT_SECRET", "ZTJlLWR1bW15LWp3dC1zZWNyZXQtZm9yLXRoZS1zbW9rZS10ZXN0LW9ubHktMzItYnl0ZXM="),
                Map.entry("MAIL_API_KEY", "re_e2e_dummy"),
                Map.entry("STRIPE_SECRET_KEY", "sk_test_e2e_dummy"),
                Map.entry("STRIPE_WEBHOOK_SECRET_KEY", WEBHOOK_SECRET),
                Map.entry("STRIPE_API_BASE", "http://host.testcontainers.internal:" + stripe.port()),
                Map.entry("GOOGLE_CLIENT_ID", "e2e-dummy"),
                Map.entry("GOOGLE_CLIENT_SECRET", "e2e-dummy"),
                Map.entry("GITHUB_CLIENT_ID", "e2e-dummy"),
                Map.entry("GITHUB_CLIENT_SECRET", "e2e-dummy"),
                Map.entry("AI_AGENT_URL", "http://localhost:8000/chat"),
                Map.entry("APP_CORS_ALLOWED_ORIGINS", "http://localhost:4200"),
                Map.entry("APP_FRONTEND_URL", "http://localhost:4200"),
                Map.entry("APP_BACKEND_URL", "http://backend:8080"),
                Map.entry("COOKIE_DOMAIN", ""));
    }

    /** The CLI build honours .dockerignore (so backend/.env never reaches the build context). */
    private void buildImage() throws IOException, InterruptedException {
        Process p = new ProcessBuilder("docker", "build", "-t", imageTag, "-f", "Dockerfile", ".")
                .redirectErrorStream(true)
                .redirectOutput(OUT_DIR.resolve("image-build.log").toFile())
                .start();
        if (!p.waitFor(15, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            throw new IllegalStateException("docker build timed out, see target/e2e/image-build.log");
        }
        if (p.exitValue() != 0) {
            throw new IllegalStateException("docker build failed, see target/e2e/image-build.log");
        }
    }

    String backendUrl() {
        return "http://" + backend.getHost() + ":" + backend.getMappedPort(8080);
    }

    String mailpitUrl() {
        return "http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025);
    }

    WireMockServer stripe() {
        return stripe;
    }

    Connection jdbc() throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    @Override
    public void close() {
        if (backend != null) {
            backend.stop();
        }
        if (logWriter != null) {
            try {
                logWriter.close();
            } catch (IOException ignored) {
                // nothing left to do
            }
        }
        mailpit.stop();
        redis.stop();
        postgres.stop();
        stripe.stop();
        network.close();
        try {
            new ProcessBuilder("docker", "rmi", "-f", imageTag).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor(1, TimeUnit.MINUTES);
        } catch (IOException | InterruptedException e) {
            System.err.println("Could not remove image " + imageTag + ": " + e.getMessage());
        }
    }
}
