package com.vendora.integration;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import com.vendora.dto.request.DtoLoginRequest;
import com.vendora.dto.request.DtoRegisterRequest;
import com.vendora.starter.VendoraBackendApplication;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.ServerSocket;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.vendora.integration.BaseIntegrationTest.POSTGRES;
import static com.vendora.integration.BaseIntegrationTest.REDIS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Real email path: dev profile -> SmtpEmailSender -> GreenMail. Does not extend
 * BaseIntegrationTest because that class replaces IEmailService with a mock.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, classes = VendoraBackendApplication.class)
@ActiveProfiles({"integration-test", "dev"})
class MailAuthIntegrationTest {

    private static final GreenMail GREEN_MAIL;

    static {
        try (ServerSocket s = new ServerSocket(0)) {
            int port = s.getLocalPort();
            GREEN_MAIL = new GreenMail(new ServerSetup(port, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        GREEN_MAIL.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.mail.host", () -> "127.0.0.1");
        registry.add("spring.mail.port", () -> GREEN_MAIL.getSmtp().getPort());
    }

    @AfterAll
    static void stop() {
        GREEN_MAIL.stop();
    }

    @Autowired TestRestTemplate restTemplate;

    private static final Pattern LINK = Pattern.compile("verify-email[?]token=([0-9a-fA-F-]{36})");

    /** Mails are sent @Async, so wait until the expected number arrived (one send can take ~6 s on a cold Windows/Docker run). */
    private void awaitMails(String email, int expected) throws Exception {
        long deadline = System.currentTimeMillis() + 30_000;
        while (mailCount(email) < expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }
    }

    private String latestToken(String email, int expectedMails) throws Exception {
        awaitMails(email, expectedMails);
        MimeMessage[] msgs = GREEN_MAIL.getReceivedMessages();
        for (int i = msgs.length - 1; i >= 0; i--) {
            if (msgs[i].getAllRecipients()[0].toString().equals(email)) {
                Matcher m = LINK.matcher(msgs[i].getContent().toString());
                if (m.find()) return m.group(1);
            }
        }
        fail("No verification mail captured for " + email);
        return null;
    }

    private int mailCount(String email) throws Exception {
        int n = 0;
        for (MimeMessage m : GREEN_MAIL.getReceivedMessages()) {
            if (m.getAllRecipients()[0].toString().equals(email)) n++;
        }
        return n;
    }

    private HttpStatus mobileLogin(String email, String password) {
        DtoLoginRequest req = new DtoLoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        return (HttpStatus) restTemplate.postForEntity("/api/auth/mobile/login", req, String.class).getStatusCode();
    }

    @Test
    void register_mail_token_verify_then_mobile_login_works() throws Exception {
        String email = BaseIntegrationTest.uid() + "@test.com";
        restTemplate.postForEntity("/api/auth/register",
                new DtoRegisterRequest(email, "Ali", "Veli", "password123", 0, null, null, null), String.class);

        String token = latestToken(email, 1);
        ResponseEntity<String> verify = restTemplate.getForEntity("/api/auth/verify-email?token=" + token, String.class);

        assertEquals(HttpStatus.OK, verify.getStatusCode());
        assertEquals(HttpStatus.OK, mobileLogin(email, "password123"));
    }

    @Test
    void re_register_inactive_sends_second_mail_and_keeps_original_password() throws Exception {
        String email = BaseIntegrationTest.uid() + "@test.com";
        restTemplate.postForEntity("/api/auth/register",
                new DtoRegisterRequest(email, "Ali", "Veli", "originalPass1", 0, null, null, null), String.class);
        ResponseEntity<String> second = restTemplate.postForEntity("/api/auth/register",
                new DtoRegisterRequest(email, "Ali", "Veli", "attackerPass1", 0, null, null, null), String.class);

        assertEquals(HttpStatus.OK, second.getStatusCode());
        awaitMails(email, 2);
        assertEquals(2, mailCount(email));

        // async sends may arrive out of order: only the newest token is still valid, so try every mailed one
        boolean verified = false;
        for (MimeMessage m : GREEN_MAIL.getReceivedMessages()) {
            if (!m.getAllRecipients()[0].toString().equals(email)) continue;
            Matcher t = LINK.matcher(m.getContent().toString());
            if (t.find() && restTemplate.getForEntity("/api/auth/verify-email?token=" + t.group(1), String.class)
                    .getStatusCode() == HttpStatus.OK) {
                verified = true;
            }
        }
        assertTrue(verified);

        assertEquals(HttpStatus.OK, mobileLogin(email, "originalPass1"));
        assertNotEquals(HttpStatus.OK, mobileLogin(email, "attackerPass1"));
    }

    @Test
    void resend_verification_returns_same_200_for_unknown_and_sends_mail_for_inactive() throws Exception {
        String email = BaseIntegrationTest.uid() + "@test.com";
        restTemplate.postForEntity("/api/auth/register",
                new DtoRegisterRequest(email, "Ali", "Veli", "password123", 0, null, null, null), String.class);

        ResponseEntity<String> known = restTemplate.postForEntity("/api/auth/resend-verification",
                java.util.Map.of("email", email), String.class);
        ResponseEntity<String> unknown = restTemplate.postForEntity("/api/auth/resend-verification",
                java.util.Map.of("email", BaseIntegrationTest.uid() + "@nowhere.com"), String.class);

        assertEquals(HttpStatus.OK, known.getStatusCode());
        assertEquals(HttpStatus.OK, unknown.getStatusCode());
        assertEquals(known.getBody(), unknown.getBody());
        awaitMails(email, 2);
        assertEquals(2, mailCount(email));
    }
}
