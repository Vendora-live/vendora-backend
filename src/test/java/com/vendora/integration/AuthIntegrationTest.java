package com.vendora.integration;

import com.vendora.account.dto.DtoLoginRequest;
import com.vendora.account.dto.DtoRegisterRequest;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

class AuthIntegrationTest extends BaseIntegrationTest {

    // ── register ──────────────────────────────────────────────────────────────

    @Test
    void register_returns_200_and_triggers_verification_email() {
        DtoRegisterRequest req = new DtoRegisterRequest(uid() + "@test.com", "Ali", "Veli", "password123", 25, "Istanbul", "Marmara", "Turkey");

        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/register", req, String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(accountMailer).sendVerificationEmail(any(), any(), any());
    }

    @Test
    void register_with_duplicate_email_returns_error() {
        String email = uid() + "@test.com";
        DtoRegisterRequest req = new DtoRegisterRequest(email, "Ali", "Veli", "password123", 0, null, null, null);

        restTemplate.postForEntity("/api/auth/register", req, String.class);
        // an unverified LOCAL account only gets a fresh mail (D5); a verified one is rejected
        User registered = userRepository.findByEmail(email).orElseThrow();
        registered.setActive(true);
        userRepository.save(registered);
        ResponseEntity<String> second = restTemplate.postForEntity("/api/auth/register", req, String.class);

        assertNotEquals(HttpStatus.OK, second.getStatusCode());
    }

    @Test
    void register_without_first_name_returns_400_validation_error() {
        DtoRegisterRequest req = new DtoRegisterRequest(uid() + "@test.com", null, "Veli", "password123", 0, null, null, null);

        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> response =
                restTemplate.postForEntity("/api/auth/register", req, com.fasterxml.jackson.databind.JsonNode.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertTrue(response.getBody().path("exception").path("message").path("firstName").size() > 0);
    }

    @Test
    void register_with_too_long_last_name_returns_400() {
        DtoRegisterRequest req = new DtoRegisterRequest(uid() + "@test.com", "Ali", "x".repeat(51), "password123", 0, null, null, null);

        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/register", req, String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void register_persists_trimmed_names_in_database() {
        String email = uid() + "@test.com";
        DtoRegisterRequest req = new DtoRegisterRequest(email, "  Furkan ", " Demirci ", "password123", 0, null, null, null);

        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/register", req, String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        User saved = userRepository.findByEmail(email).orElseThrow();
        assertEquals("Furkan", saved.getFirstName());
        assertEquals("Demirci", saved.getLastName());
    }

    // ── error page ────────────────────────────────────────────────────────────

    @Test
    void error_page_is_public_so_server_errors_are_not_masked_as_401() {
        ResponseEntity<String> response = restTemplate.getForEntity("/error", String.class);

        assertNotEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    }

    // ── login ─────────────────────────────────────────────────────────────────

    @Test
    void login_active_user_returns_200_and_sets_access_token_cookie() {
        String email = uid() + "@test.com";
        String password = "testPass1";
        createActiveUser(email, password, RoleType.INDIVIDUAL);

        DtoLoginRequest req = new DtoLoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login", req, String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        List<String> cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertNotNull(cookies, "No Set-Cookie header in login response");
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("access_token=")),
                "access_token cookie not set");
    }

    @Test
    void login_inactive_user_returns_error() {
        String email = uid() + "@test.com";
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("pass123"));
        user.setActive(false);
        userRepository.save(user);

        DtoLoginRequest req = new DtoLoginRequest();
        req.setEmail(email);
        req.setPassword("pass123");
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login", req, String.class);

        assertNotEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void login_wrong_password_returns_error() {
        String email = uid() + "@test.com";
        createActiveUser(email, "correctpass", RoleType.INDIVIDUAL);

        DtoLoginRequest req = new DtoLoginRequest();
        req.setEmail(email);
        req.setPassword("wrongpass");
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login", req, String.class);

        assertNotEquals(HttpStatus.OK, response.getStatusCode());
    }

    // ── JWT authentication ────────────────────────────────────────────────────

    @Test
    void request_to_protected_endpoint_without_token_returns_401() {
        ResponseEntity<String> response = restTemplate.getForEntity("/api/carts/my-cart", String.class);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    }

    @Test
    void request_to_protected_endpoint_with_valid_token_returns_200() {
        User user = createActiveUser(uid() + "@test.com", "pass", RoleType.INDIVIDUAL);
        String token = tokenFor(user);

        HttpEntity<Void> request = new HttpEntity<>(bearerHeaders(token));
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/carts/my-cart", HttpMethod.GET, request, String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void corporate_endpoint_rejects_individual_user_token() {
        User individual = createActiveUser(uid() + "@test.com", "pass", RoleType.INDIVIDUAL);
        String token = tokenFor(individual);

        HttpEntity<Void> request = new HttpEntity<>(bearerHeaders(token));
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/refunds/store/1", HttpMethod.GET, request, String.class);

        // Security config denies access (401 or 403) — either way the resource is not accessible
        assertNotEquals(HttpStatus.OK, response.getStatusCode());
    }
}
