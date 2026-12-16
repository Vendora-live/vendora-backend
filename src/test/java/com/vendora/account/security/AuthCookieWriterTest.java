package com.vendora.account.security;

import com.vendora.account.StoreIdLookup;
import com.vendora.account.dto.DtoAuthResponse;
import com.vendora.account.domain.RefreshToken;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.account.internal.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AuthCookieWriterTest {

    private JwtService jwtService;
    private RefreshTokenRepository refreshTokens;
    private StoreIdLookup storeIdLookup;
    private AuthCookieWriter writer;

    @BeforeEach
    void setUp() {
        jwtService = mock(JwtService.class);
        refreshTokens = mock(RefreshTokenRepository.class);
        storeIdLookup = mock(StoreIdLookup.class);
        when(storeIdLookup.findStoreId(7L)).thenReturn(Optional.of(42L));
        writer = new AuthCookieWriter(jwtService, refreshTokens, storeIdLookup);
        ReflectionTestUtils.setField(writer, "frontendUrl", "https://vendora.example");
        ReflectionTestUtils.setField(writer, "cookieDomain", "vendora.example");
    }

    private User corporateUser() {
        User u = new User();
        u.setId(7L);
        u.setEmail("c@test.com");
        u.setRoleType(RoleType.CORPORATE);
        return u;
    }

    private static String cookie(List<String> cookies, String name) {
        return cookies.stream().filter(c -> c.startsWith(name + "=")).findFirst().orElseThrow();
    }

    @Test
    void writeLogin_revokes_old_tokens_saves_a_new_one_and_sets_three_cookies() {
        User u = corporateUser();
        when(jwtService.generateAccessToken(u)).thenReturn("access");
        when(jwtService.generateRefreshTokenValue()).thenReturn("refresh");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writeLogin(response, u);

        verify(refreshTokens).revokeAllByUser(eq(u), any());
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(saved.capture());
        assertEquals("refresh", saved.getValue().getToken());

        List<String> cookies = response.getHeaders("Set-Cookie");
        assertEquals(3, cookies.size());
        String access = cookie(cookies, "access_token");
        assertTrue(access.startsWith("access_token=access"), access);
        assertTrue(access.contains("Path=/;") && access.contains("Max-Age=900") && access.contains("HttpOnly")
                && access.contains("Secure") && access.contains("SameSite=Lax") && access.contains("Domain=vendora.example"), access);
        String refresh = cookie(cookies, "refresh_token");
        assertTrue(refresh.contains("Path=/api/auth/refresh") && refresh.contains("Max-Age=604800")
                && refresh.contains("HttpOnly") && refresh.contains("SameSite=Lax"), refresh);
        String meta = cookie(cookies, "user_meta");
        assertTrue(meta.contains("Path=/;") && meta.contains("Max-Age=2592000") && !meta.contains("HttpOnly"), meta);

        String value = meta.substring("user_meta=".length(), meta.indexOf(';'));
        String json = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
        assertEquals("{\"userId\":7,\"email\":\"c@test.com\",\"role\":\"CORPORATE\",\"theme\":\"light\","
                + "\"language\":\"tr\",\"storeId\":42}", json);
    }

    @Test
    void writeLogin_without_revoking_keeps_other_sessions_but_still_issues_cookies() {
        User u = corporateUser();
        when(jwtService.generateAccessToken(u)).thenReturn("access");
        when(jwtService.generateRefreshTokenValue()).thenReturn("refresh");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writeLogin(response, u, false);

        verify(refreshTokens, never()).revokeAllByUser(any(), any());
        verify(refreshTokens).save(any(RefreshToken.class));
        assertEquals(3, response.getHeaders("Set-Cookie").size());
    }

    @Test
    void setAuthCookies_uses_strict_secure_cookies_from_the_auth_response() {
        DtoAuthResponse auth = new DtoAuthResponse("a", "r", RoleType.INDIVIDUAL, 3L, null, "i@test.com", "dark", "en");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.setAuthCookies(response, auth);

        List<String> cookies = response.getHeaders("Set-Cookie");
        assertEquals(3, cookies.size());
        assertTrue(cookies.stream().allMatch(c -> c.contains("SameSite=Strict") && c.contains("Secure")), cookies.toString());
        String meta = cookie(cookies, "user_meta");
        String value = meta.substring("user_meta=".length(), meta.indexOf(';'));
        assertEquals("{\"userId\":3,\"email\":\"i@test.com\",\"role\":\"INDIVIDUAL\",\"theme\":\"dark\",\"language\":\"en\"}",
                new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8));
    }

    @Test
    void writePending2fa_sets_the_short_lived_cookie_on_the_auth_path() {
        User u = corporateUser();
        when(jwtService.generatePending2faToken(u)).thenReturn("pending");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writePending2fa(response, u);

        String c = response.getHeader("Set-Cookie");
        assertTrue(c.startsWith("pending_2fa=pending") && c.contains("Path=/api/auth") && c.contains("Max-Age=300")
                && c.contains("HttpOnly") && c.contains("SameSite=Lax"), c);
    }
}
