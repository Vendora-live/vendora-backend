package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.User;
import com.vendora.account.domain.AuthProvider;
import com.vendora.account.domain.RoleType;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TwoFactorIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    /** Each test uses its own X-Real-IP so the IP-keyed rate limits never leak between tests. */
    private HttpHeaders headers(String ip) {
        HttpHeaders h = new HttpHeaders();
        h.set("X-Real-IP", ip);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    private String freshIp() {
        return "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
    }

    private String totp(String secret) throws Exception {
        long bucket = new SystemTimeProvider().getTime() / 30;
        return new DefaultCodeGenerator().generate(secret, bucket);
    }

    private JsonNode post(String url, Object body, HttpHeaders h) {
        ResponseEntity<JsonNode> r = restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(body, h), JsonNode.class);
        return r.getBody();
    }

    private ResponseEntity<JsonNode> postRaw(String url, Object body, HttpHeaders h) {
        return restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(body, h), JsonNode.class);
    }

    private static class Enabled {
        User user; String secret; String ip; List<String> codes;
    }

    private Enabled userWithTwoFactor(AuthProvider provider) throws Exception {
        Enabled e = new Enabled();
        e.ip = freshIp();
        e.user = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        e.user.setProvider(provider);
        userRepository.save(e.user);
        HttpHeaders auth = headers(e.ip);
        auth.setBearerAuth(tokenFor(e.user));
        ResponseEntity<JsonNode> setup = restTemplate.exchange("/api/users/2fa/setup", HttpMethod.GET,
                new HttpEntity<>(auth), JsonNode.class);
        e.secret = setup.getBody().path("payload").path("secret").asText();
        JsonNode enable = post("/api/users/2fa/enable", Map.of("code", totp(e.secret)), auth);
        e.codes = new ArrayList<>();
        enable.path("payload").path("recoveryCodes").forEach(n -> e.codes.add(n.asText()));
        return e;
    }

    private HttpHeaders authHeaders(Enabled e) {
        HttpHeaders h = headers(e.ip);
        h.setBearerAuth(tokenFor(e.user));
        return h;
    }

    private int recoveryRows(User u) {
        return jdbc.queryForObject("SELECT count(*) FROM recovery_codes WHERE user_id = ?", Integer.class, u.getId());
    }

    // ── enable / status ──────────────────────────────────────────────────────

    @Test
    void enable_returns_ten_codes_and_status_reports_them() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);

        assertEquals(10, e.codes.size());
        assertEquals(10, recoveryRows(e.user));
        ResponseEntity<JsonNode> status = restTemplate.exchange("/api/users/2fa/status", HttpMethod.GET,
                new HttpEntity<>(authHeaders(e)), JsonNode.class);
        assertTrue(status.getBody().path("payload").path("enabled").asBoolean());
        assertEquals(10, status.getBody().path("payload").path("recoveryCodesLeft").asInt());
    }

    @Test
    void enable_with_a_recovery_style_code_is_rejected() throws Exception {
        User u = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        HttpHeaders h = headers(freshIp());
        h.setBearerAuth(tokenFor(u));
        restTemplate.exchange("/api/users/2fa/setup", HttpMethod.GET, new HttpEntity<>(h), JsonNode.class);

        ResponseEntity<JsonNode> r = postRaw("/api/users/2fa/enable", Map.of("code", "abcd-efgh"), h);

        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertEquals("TWO_FACTOR_INVALID_CODE", r.getBody().path("exception").path("errorKey").asText());
    }

    // ── verify-totp ──────────────────────────────────────────────────────────

    private String pendingToken(Enabled e) {
        return jwtService.generatePending2faToken(e.user);
    }

    @Test
    void web_verify_totp_accepts_recovery_code_once() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);
        String code = e.codes.get(0);

        ResponseEntity<JsonNode> first = postRaw("/api/auth/verify-totp",
                Map.of("pendingToken", pendingToken(e), "code", code.toUpperCase()), headers(e.ip));
        ResponseEntity<JsonNode> second = postRaw("/api/auth/verify-totp",
                Map.of("pendingToken", pendingToken(e), "code", code), headers(e.ip));

        assertEquals(HttpStatus.OK, first.getStatusCode());
        assertTrue(first.getHeaders().get(HttpHeaders.SET_COOKIE).stream().anyMatch(c -> c.startsWith("access_token=")));
        assertEquals(HttpStatus.BAD_REQUEST, second.getStatusCode());
        assertEquals("TWO_FACTOR_INVALID_CODE", second.getBody().path("exception").path("errorKey").asText());
    }

    @Test
    void mobile_verify_totp_accepts_recovery_code_without_dash_and_spaces() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);
        String code = e.codes.get(1);
        String messy = " " + code.substring(0, 4).toUpperCase() + " " + code.substring(5) + " ";

        JsonNode r = post("/api/auth/mobile/verify-totp",
                Map.of("pendingToken", pendingToken(e), "code", messy), headers(e.ip));

        assertFalse(r.path("payload").path("accessToken").asText().isEmpty());
    }

    @Test
    void web_verify_totp_reads_pending_token_from_cookie_and_clears_it() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.GOOGLE);
        HttpHeaders h = headers(e.ip);
        h.set(HttpHeaders.COOKIE, "pending_2fa=" + pendingToken(e));

        ResponseEntity<JsonNode> r = postRaw("/api/auth/verify-totp", Map.of("code", totp(e.secret)), h);

        assertEquals(HttpStatus.OK, r.getStatusCode());
        List<String> cookies = r.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("access_token=") && c.length() > 20));
        String cleared = cookies.stream().filter(c -> c.startsWith("pending_2fa=")).findFirst().orElseThrow();
        assertTrue(cleared.contains("Max-Age=0"), cleared);
        assertTrue(cleared.contains("Path=/api/auth"), cleared);
    }

    @Test
    void web_verify_totp_without_any_pending_token_is_rejected() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);

        ResponseEntity<JsonNode> r = postRaw("/api/auth/verify-totp", Map.of("code", totp(e.secret)), headers(e.ip));

        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertEquals("TWO_FACTOR_PENDING_TOKEN_INVALID", r.getBody().path("exception").path("errorKey").asText());
    }

    // ── recovery-codes regenerate ────────────────────────────────────────────

    @Test
    void regenerate_needs_valid_totp_and_invalidates_old_codes() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);
        String old = e.codes.get(0);

        ResponseEntity<JsonNode> bad = postRaw("/api/users/2fa/recovery-codes", Map.of("code", old), authHeaders(e));
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());
        assertEquals(10, recoveryRows(e.user));

        JsonNode ok = post("/api/users/2fa/recovery-codes", Map.of("code", totp(e.secret)), authHeaders(e));
        assertEquals(10, ok.path("payload").path("recoveryCodes").size());
        ResponseEntity<JsonNode> useOld = postRaw("/api/auth/verify-totp",
                Map.of("pendingToken", pendingToken(e), "code", old), headers(e.ip));
        assertEquals(HttpStatus.BAD_REQUEST, useOld.getStatusCode());
    }

    // ── disable ──────────────────────────────────────────────────────────────

    @Test
    void disable_with_totp_clears_everything() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);

        ResponseEntity<JsonNode> r = postRaw("/api/users/2fa/disable", Map.of("code", totp(e.secret)), authHeaders(e));

        assertEquals(HttpStatus.OK, r.getStatusCode());
        User after = userRepository.findByEmail(e.user.getEmail()).orElseThrow();
        assertFalse(after.isTwoFactorEnabled());
        assertNull(after.getTotpSecret());
        assertEquals(0, recoveryRows(e.user));
    }

    @Test
    void disable_with_recovery_code_works_for_a_google_user_without_password() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.GOOGLE);

        ResponseEntity<JsonNode> r = postRaw("/api/users/2fa/disable",
                Map.of("code", e.codes.get(3)), authHeaders(e));

        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertFalse(userRepository.findByEmail(e.user.getEmail()).orElseThrow().isTwoFactorEnabled());
        assertEquals(0, recoveryRows(e.user));
    }

    @Test
    void disable_with_wrong_code_fails_and_keeps_2fa() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);

        ResponseEntity<JsonNode> r = postRaw("/api/users/2fa/disable", Map.of("code", "000000"), authHeaders(e));

        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertEquals("TWO_FACTOR_INVALID_CODE", r.getBody().path("exception").path("errorKey").asText());
        assertTrue(userRepository.findByEmail(e.user.getEmail()).orElseThrow().isTwoFactorEnabled());
    }

    // ── rate limit ───────────────────────────────────────────────────────────

    private void assertSixthCallIs429(String url, Object body, HttpHeaders h) {
        for (int i = 1; i <= 5; i++) {
            assertNotEquals(HttpStatus.TOO_MANY_REQUESTS, postRaw(url, body, h).getStatusCode(), "call " + i);
        }
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, postRaw(url, body, h).getStatusCode());
    }

    @Test
    void web_verify_totp_is_rate_limited() {
        assertSixthCallIs429("/api/auth/verify-totp", Map.of("pendingToken", "x", "code", "000000"), headers(freshIp()));
    }

    @Test
    void mobile_verify_totp_is_rate_limited() {
        assertSixthCallIs429("/api/auth/mobile/verify-totp", Map.of("pendingToken", "x", "code", "000000"), headers(freshIp()));
    }

    @Test
    void disable_is_rate_limited() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);
        assertSixthCallIs429("/api/users/2fa/disable", Map.of("code", "000000"), authHeaders(e));
    }

    @Test
    void recovery_codes_endpoint_is_rate_limited() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);
        assertSixthCallIs429("/api/users/2fa/recovery-codes", Map.of("code", "000000"), authHeaders(e));
    }

    @Test
    void failed_codes_are_capped_per_account_even_across_ips() throws Exception {
        Enabled e = userWithTwoFactor(AuthProvider.LOCAL);
        for (int i = 0; i < 5; i++) {
            ResponseEntity<JsonNode> r = postRaw("/api/auth/verify-totp",
                    Map.of("pendingToken", pendingToken(e), "code", "000000"), headers(freshIp()));
            assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode(), "attempt " + (i + 1));
        }

        // sixth attempt from a new IP, with a valid code, is still refused
        ResponseEntity<JsonNode> locked = postRaw("/api/auth/verify-totp",
                Map.of("pendingToken", pendingToken(e), "code", totp(e.secret)), headers(freshIp()));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, locked.getStatusCode());
        assertEquals("TOO_MANY_ATTEMPTS", locked.getBody().path("exception").path("errorKey").asText());
    }
}
