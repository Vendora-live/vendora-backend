package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WebHandoffIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private StringRedisTemplate redis;

    private HttpHeaders headers(String ip) {
        HttpHeaders h = new HttpHeaders();
        h.set("X-Real-IP", ip);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    private String freshIp() {
        return "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
    }

    private String sha256Hex(String s) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    private ResponseEntity<JsonNode> create(User user, String ip) {
        HttpHeaders h = headers(ip);
        h.setBearerAuth(tokenFor(user));
        return restTemplate.exchange("/api/auth/mobile/web-handoff", HttpMethod.POST, new HttpEntity<>(h), JsonNode.class);
    }

    private String createCode(User user) {
        ResponseEntity<JsonNode> r = create(user, freshIp());
        assertEquals(HttpStatus.OK, r.getStatusCode());
        return r.getBody().path("payload").path("code").asText();
    }

    private ResponseEntity<JsonNode> exchange(String code, String ip) {
        return restTemplate.exchange("/api/auth/web-handoff", HttpMethod.POST,
                new HttpEntity<>(Map.of("code", code), headers(ip)), JsonNode.class);
    }

    private void assertInvalid(ResponseEntity<JsonNode> r) {
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertEquals("HANDOFF_CODE_INVALID", r.getBody().path("exception").path("errorKey").asText());
    }

    @Test
    void valid_code_sets_auth_cookies_and_returns_the_role() {
        User corp = createActiveUser(uid() + "@test.com", "pass12345", RoleType.CORPORATE);
        String code = createCode(corp);

        ResponseEntity<JsonNode> r = exchange(code, freshIp());

        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("CORPORATE", r.getBody().path("payload").path("role").asText());
        List<String> cookies = r.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertNotNull(cookies);
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("access_token=") && c.contains("HttpOnly")));
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("refresh_token=")));
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("user_meta=")));
    }

    @Test
    void exchange_does_not_log_the_mobile_app_out() {
        User u = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        ResponseEntity<JsonNode> login = restTemplate.exchange("/api/auth/mobile/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("email", u.getEmail(), "password", "pass12345"), headers(freshIp())), JsonNode.class);
        assertEquals(HttpStatus.OK, login.getStatusCode());
        String mobileRefresh = login.getBody().path("payload").path("refreshToken").asText();
        String code = createCode(u);

        assertEquals(HttpStatus.OK, exchange(code, freshIp()).getStatusCode());

        ResponseEntity<JsonNode> refreshed = restTemplate.exchange("/api/auth/mobile/refresh", HttpMethod.POST,
                new HttpEntity<>(Map.of("refreshToken", mobileRefresh), headers(freshIp())), JsonNode.class);
        assertEquals(HttpStatus.OK, refreshed.getStatusCode());
    }

    @Test
    void code_is_32_random_bytes_base64url_and_unique() {
        User u = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        String a = createCode(u);
        String b = createCode(u);

        assertTrue(a.matches("[A-Za-z0-9_-]{43}"), a);
        assertNotEquals(a, b);
    }

    @Test
    void reused_code_is_rejected() {
        User u = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        String code = createCode(u);
        String ip = freshIp();

        assertEquals(HttpStatus.OK, exchange(code, ip).getStatusCode());
        assertInvalid(exchange(code, ip));
    }

    @Test
    void unknown_and_blank_codes_are_rejected() {
        String ip = freshIp();
        assertInvalid(exchange("not-a-real-code", ip));
        assertInvalid(exchange("", ip));
    }

    @Test
    void expired_code_is_rejected() throws Exception {
        User u = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        String code = createCode(u);
        String key = "handoff:" + sha256Hex(code);
        Long ttl = redis.getExpire(key);
        assertTrue(ttl != null && ttl > 0 && ttl <= 60, "ttl was " + ttl);

        redis.expire(key, java.time.Duration.ofMillis(300));
        Thread.sleep(800);

        assertInvalid(exchange(code, freshIp()));
    }

    @Test
    void redis_holds_only_the_hash_never_the_plain_code() throws Exception {
        User u = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        String code = createCode(u);

        assertEquals(String.valueOf(u.getId()), redis.opsForValue().get("handoff:" + sha256Hex(code)));
        Set<String> keys = redis.keys("handoff:*");
        assertTrue(keys.stream().noneMatch(k -> k.contains(code)));
    }

    @Test
    void code_of_an_inactive_user_is_rejected() {
        User u = createActiveUser(uid() + "@test.com", "pass12345", RoleType.INDIVIDUAL);
        String code = createCode(u);
        u.setActive(false);
        userRepository.save(u);

        assertInvalid(exchange(code, freshIp()));
    }

    @Test
    void create_without_bearer_is_unauthorized() {
        ResponseEntity<JsonNode> r = restTemplate.exchange("/api/auth/mobile/web-handoff", HttpMethod.POST,
                new HttpEntity<>(headers(freshIp())), JsonNode.class);

        assertEquals(HttpStatus.UNAUTHORIZED, r.getStatusCode());
    }

    @Test
    void eleventh_exchange_in_the_window_is_rate_limited() {
        String ip = freshIp();
        for (int i = 0; i < 10; i++) {
            assertInvalid(exchange("bogus-" + i, ip));
        }
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange("bogus-11", ip).getStatusCode());
    }
}
