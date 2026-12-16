package com.vendora.integration;

import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MobileLoginRateLimitIntegrationTest extends BaseIntegrationTest {

    private ResponseEntity<String> mobileLogin(String email, String ip) {
        HttpHeaders h = new HttpHeaders();
        h.set("X-Real-IP", ip);
        h.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange("/api/auth/mobile/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("email", email, "password", "wrong-pass"), h), String.class);
    }

    @Test
    void eleventhMobileLoginWithinWindowIsRateLimited() {
        String ip = "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
        String email = uid() + "@test.com";
        createActiveUser(email, "pass12345", RoleType.INDIVIDUAL);

        for (int i = 0; i < 10; i++) {
            assertEquals(HttpStatus.BAD_REQUEST, mobileLogin(email, ip).getStatusCode(), "attempt " + (i + 1));
        }

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, mobileLogin(email, ip).getStatusCode());
    }

    @Test
    void spoofedForwardedForDoesNotResetTheCounter() {
        String ip = "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
        String email = uid() + "@test.com";
        createActiveUser(email, "pass12345", RoleType.INDIVIDUAL);

        for (int i = 0; i < 10; i++) {
            HttpHeaders h = new HttpHeaders();
            h.set("X-Real-IP", ip);
            h.set("X-Forwarded-For", "9.9.9." + i);
            h.setContentType(MediaType.APPLICATION_JSON);
            assertEquals(HttpStatus.BAD_REQUEST, restTemplate.exchange("/api/auth/mobile/login", HttpMethod.POST,
                    new HttpEntity<>(Map.of("email", email, "password", "wrong-pass"), h), String.class).getStatusCode());
        }

        HttpHeaders h = new HttpHeaders();
        h.set("X-Real-IP", ip);
        h.set("X-Forwarded-For", "8.8.8.8");
        h.setContentType(MediaType.APPLICATION_JSON);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, restTemplate.exchange("/api/auth/mobile/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("email", email, "password", "wrong-pass"), h), String.class).getStatusCode());
    }
}
