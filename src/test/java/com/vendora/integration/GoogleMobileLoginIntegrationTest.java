package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.User;
import com.vendora.account.domain.AuthProvider;
import com.vendora.account.domain.RoleType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.internal.GoogleIdTokenService;
import com.vendora.account.internal.GoogleIdTokenService.GoogleIdentity;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.*;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class GoogleMobileLoginIntegrationTest extends BaseIntegrationTest {

    @MockBean
    GoogleIdTokenService googleIdTokenService;

    private HttpHeaders headers(String ip) {
        HttpHeaders h = new HttpHeaders();
        h.set("X-Real-IP", ip);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    private String freshIp() {
        return "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
    }

    private ResponseEntity<JsonNode> post(String url, Object body, String ip) {
        return restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(body, headers(ip)), JsonNode.class);
    }

    private ResponseEntity<JsonNode> google(String idToken, String ip) {
        return post("/api/auth/mobile/google", Map.of("idToken", idToken), ip);
    }

    @Test
    void invalidTokenIsRejectedWith400() {
        when(googleIdTokenService.verify("bad"))
                .thenThrow(new BaseException(new ErrorMessage(MessageType.GOOGLE_TOKEN_INVALID, null)));

        ResponseEntity<JsonNode> r = google("bad", freshIp());

        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertEquals("GOOGLE_TOKEN_INVALID", r.getBody().path("exception").path("errorKey").asText());
    }

    @Test
    void blankIdTokenIsRejectedWith400() {
        ResponseEntity<JsonNode> r = google("", freshIp());

        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
    }

    @Test
    void newEmailCreatesUserWithNamesAndReturnsTokens() {
        String email = uid() + "@gmail.test";
        when(googleIdTokenService.verify("new")).thenReturn(new GoogleIdentity(email, true, "Ada", "Lovelace"));

        ResponseEntity<JsonNode> r = google("new", freshIp());

        assertEquals(HttpStatus.OK, r.getStatusCode());
        JsonNode p = r.getBody().path("payload");
        assertFalse(p.path("accessToken").asText().isEmpty());
        assertFalse(p.path("refreshToken").asText().isEmpty());
        User u = userRepository.findByEmail(email).orElseThrow();
        assertEquals("Ada", u.getFirstName());
        assertEquals("Lovelace", u.getLastName());
        assertEquals(AuthProvider.GOOGLE, u.getProvider());
        assertEquals(RoleType.INDIVIDUAL, u.getRoleType());
        assertTrue(cartRepository.findAll().stream().anyMatch(c -> c.getUser().getId().equals(u.getId())));
    }

    @Test
    void existingUserGetsTokensAndKeepsNames() {
        User u = createActiveUser(uid() + "@gmail.test", "pass12345", RoleType.INDIVIDUAL);
        u.setFirstName("Keep");
        userRepository.save(u);
        when(googleIdTokenService.verify("old")).thenReturn(new GoogleIdentity(u.getEmail(), true, "Other", "Name"));

        ResponseEntity<JsonNode> r = google("old", freshIp());

        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertFalse(r.getBody().path("payload").path("accessToken").asText().isEmpty());
        assertEquals("Keep", userRepository.findByEmail(u.getEmail()).orElseThrow().getFirstName());
    }

    @Test
    void unverifiedLocalAccountIsActivatedAndPreRegisteredPasswordStopsWorking() {
        String email = uid() + "@gmail.test";
        User u = createActiveUser(email, "attacker-pass-1", RoleType.INDIVIDUAL);
        u.setActive(false);
        u.setProvider(AuthProvider.LOCAL);
        userRepository.save(u);
        when(googleIdTokenService.verify("owner")).thenReturn(new GoogleIdentity(email, true, "Own", "Er"));

        ResponseEntity<JsonNode> r = google("owner", freshIp());

        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertFalse(r.getBody().path("payload").path("accessToken").asText().isEmpty());
        User after = userRepository.findByEmail(email).orElseThrow();
        assertTrue(after.isActive());
        assertFalse(passwordEncoder.matches("attacker-pass-1", after.getPasswordHash()));
    }

    @Test
    void twoFactorUserGetsPendingTokenThenVerifyTotpIssuesTokens() throws Exception {
        String ip = freshIp();
        User u = createActiveUser(uid() + "@gmail.test", "pass12345", RoleType.INDIVIDUAL);
        u.setProvider(AuthProvider.GOOGLE);
        userRepository.save(u);
        HttpHeaders auth = headers(ip);
        auth.setBearerAuth(tokenFor(u));
        ResponseEntity<JsonNode> setup = restTemplate.exchange("/api/users/2fa/setup", HttpMethod.GET,
                new HttpEntity<>(auth), JsonNode.class);
        String secret = setup.getBody().path("payload").path("secret").asText();
        long bucket = new SystemTimeProvider().getTime() / 30;
        String code = new DefaultCodeGenerator().generate(secret, bucket);
        restTemplate.exchange("/api/users/2fa/enable", HttpMethod.POST,
                new HttpEntity<>(Map.of("code", code), auth), JsonNode.class);
        when(googleIdTokenService.verify("tfa")).thenReturn(new GoogleIdentity(u.getEmail(), true, "A", "B"));

        JsonNode p = google("tfa", ip).getBody().path("payload");

        assertTrue(p.path("requiresTwoFactor").asBoolean());
        assertTrue(p.path("accessToken").isNull() || p.path("accessToken").isMissingNode());
        assertTrue(p.path("refreshToken").isNull() || p.path("refreshToken").isMissingNode());
        String pending = p.path("twoFactorPendingToken").asText();
        assertFalse(pending.isEmpty());

        String fresh = new DefaultCodeGenerator().generate(secret, new SystemTimeProvider().getTime() / 30);
        JsonNode done = post("/api/auth/mobile/verify-totp",
                Map.of("pendingToken", pending, "code", fresh), ip).getBody().path("payload");
        assertFalse(done.path("accessToken").asText().isEmpty());
        assertFalse(done.path("refreshToken").asText().isEmpty());
    }

    @Test
    void eleventhGoogleCallFromSameIpIsRateLimited() {
        String ip = freshIp();
        when(googleIdTokenService.verify("bad"))
                .thenThrow(new BaseException(new ErrorMessage(MessageType.GOOGLE_TOKEN_INVALID, null)));
        for (int i = 0; i < 10; i++) {
            assertEquals(HttpStatus.BAD_REQUEST, google("bad", ip).getStatusCode());
        }

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, google("bad", ip).getStatusCode());
    }
}
