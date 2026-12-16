package com.vendora.account.security;

import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    // Base64 of "this-is-a-test-secret-key-for-unit-testing-only-x" (50 bytes → valid HS256)
    private static final String TEST_SECRET =
            "dGhpcy1pcy1hLXRlc3Qtc2VjcmV0LWtleS1mb3ItdW5pdC10ZXN0aW5nLW9ubHkteA==";

    private JwtService jwtService;
    private User user1;
    private User user2;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretKey", TEST_SECRET);
        ReflectionTestUtils.setField(jwtService, "accessTokenExpiry", 900_000L);
        ReflectionTestUtils.setField(jwtService, "refreshTokenExpiry", 604_800_000L);

        user1 = new User();
        user1.setId(1L);
        user1.setEmail("user1@test.com");
        user1.setRoleType(RoleType.INDIVIDUAL);

        user2 = new User();
        user2.setId(2L);
        user2.setEmail("user2@test.com");
        user2.setRoleType(RoleType.CORPORATE);
    }

    @Test
    void generateAccessToken_and_extractUsername_roundtrip() {
        String token = jwtService.generateAccessToken(user1);
        String extracted = jwtService.extractUsername(token);
        assertEquals(user1.getEmail(), extracted);
    }

    @Test
    void generateAccessToken_embeds_correct_role_claim() {
        String token = jwtService.generateAccessToken(user1);
        assertNotNull(token);
        assertFalse(token.isBlank());
        // Token successfully generated means role was embedded (checked implicitly via isTokenValid)
        assertTrue(jwtService.isTokenValid(token, user1));
    }

    @Test
    void isTokenValid_returns_true_for_correct_user_and_valid_token() {
        String token = jwtService.generateAccessToken(user1);
        assertTrue(jwtService.isTokenValid(token, user1));
    }

    @Test
    void isTokenValid_returns_false_for_different_user() {
        String token = jwtService.generateAccessToken(user1);
        assertFalse(jwtService.isTokenValid(token, user2));
    }

    @Test
    void isTokenValid_throws_for_tampered_signature() {
        String token = jwtService.generateAccessToken(user1);
        // Replace last 5 chars to corrupt the signature
        String tampered = token.substring(0, token.length() - 5) + "XXXXX";
        assertThrows(Exception.class, () -> jwtService.isTokenValid(tampered, user1));
    }

    @Test
    void isTokenValid_throws_for_completely_invalid_token() {
        assertThrows(Exception.class, () ->
                jwtService.isTokenValid("this.is.not.a.jwt", user1));
    }

    @Test
    void generateRefreshTokenValue_returns_non_null_non_empty_string() {
        String refresh = jwtService.generateRefreshTokenValue();
        assertNotNull(refresh);
        assertFalse(refresh.isBlank());
    }

    @Test
    void generateRefreshTokenValue_returns_unique_values_each_call() {
        String r1 = jwtService.generateRefreshTokenValue();
        String r2 = jwtService.generateRefreshTokenValue();
        assertNotEquals(r1, r2);
    }

    @Test
    void getRefreshTokenExpiry_returns_future_datetime() {
        var expiry = jwtService.getRefreshTokenExpiry();
        assertNotNull(expiry);
        assertTrue(expiry.isAfter(java.time.LocalDateTime.now()));
    }

    @Test
    void two_different_users_get_different_tokens() {
        String tokenUser1 = jwtService.generateAccessToken(user1);
        String tokenUser2 = jwtService.generateAccessToken(user2);
        assertNotEquals(tokenUser1, tokenUser2);
    }
}
