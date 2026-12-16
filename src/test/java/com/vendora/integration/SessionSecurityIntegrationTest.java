package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.account.domain.RefreshToken;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.TokenType;
import com.vendora.account.internal.RefreshTokenRepository;
import com.vendora.account.IVerificationTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SessionSecurityIntegrationTest extends BaseIntegrationTest {

    @Autowired private RefreshTokenRepository refreshTokens;
    @Autowired private IVerificationTokenService verificationTokens;

    private User user() {
        return createActiveUser(uid() + "@test.com", "oldpass123", RoleType.INDIVIDUAL);
    }

    private String issue(User user) {
        RefreshToken token = new RefreshToken();
        token.setToken(UUID.randomUUID().toString());
        token.setUser(user);
        token.setExpiresAt(LocalDateTime.now().plusDays(1));
        return refreshTokens.save(token).getToken();
    }

    private ResponseEntity<JsonNode> refresh(String token) {
        return restTemplate.postForEntity("/api/auth/mobile/refresh", Map.of("refreshToken", token), JsonNode.class);
    }

    private static void assertRejected(String errorKey, ResponseEntity<JsonNode> response) {
        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals(errorKey, response.getBody().at("/exception/errorKey").asText());
    }

    private void backdateRevocation(String token, int seconds) {
        RefreshToken row = refreshTokens.findByToken(token).orElseThrow();
        row.setRevokedAt(LocalDateTime.now().minusSeconds(seconds));
        refreshTokens.save(row);
    }

    @Test
    void a_dead_refresh_token_is_a_401_so_clients_end_the_session() {
        User user = user();
        String token = issue(user);
        refreshTokens.revokeAllByUser(user, LocalDateTime.now());

        assertRejected("REFRESH_TOKEN_IS_EXPIRED", refresh(token));
        assertRejected("REFRESH_TOKEN_NOT_FOUND", refresh(UUID.randomUUID().toString()));
    }

    @Test
    void reusing_a_rotated_token_closes_every_session_of_the_user() {
        User user = user();
        String stolen = issue(user);
        String otherDevice = issue(user);
        String rotated = refresh(stolen).getBody().at("/payload/refreshToken").asText();
        backdateRevocation(stolen, 120);

        assertRejected("REFRESH_TOKEN_REUSE_DETECTED", refresh(stolen));

        assertRejected("REFRESH_TOKEN_IS_EXPIRED", refresh(rotated));
        assertRejected("REFRESH_TOKEN_IS_EXPIRED", refresh(otherDevice));
    }

    @Test
    void two_refreshes_at_the_same_moment_are_not_treated_as_theft() {
        String token = issue(user());
        String rotated = refresh(token).getBody().at("/payload/refreshToken").asText();

        assertRejected("REFRESH_TOKEN_IS_EXPIRED", refresh(token));

        assertEquals(HttpStatus.OK, refresh(rotated).getStatusCode());
    }

    @Test
    void password_reset_closes_existing_sessions() {
        User user = user();
        String session = issue(user);
        String reset = new TransactionTemplate(txManager).execute(
                s -> verificationTokens.createToken(user, TokenType.PASSWORD_RESET, 15).getToken());

        ResponseEntity<JsonNode> response = restTemplate.postForEntity("/api/auth/reset-password",
                Map.of("token", reset, "newPassword", "brandNew123"), JsonNode.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertRejected("REFRESH_TOKEN_IS_EXPIRED", refresh(session));
    }
}
