package com.vendora.account.security;

import com.vendora.account.StoreIdLookup;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.account.internal.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OAuth2AuthenticationSuccessHandlerTest {

    private JwtService jwtService;
    private RefreshTokenRepository refreshTokens;
    private OAuth2AuthenticationSuccessHandler handler;

    @BeforeEach
    void setUp() {
        jwtService = mock(JwtService.class);
        refreshTokens = mock(RefreshTokenRepository.class);
        AuthCookieWriter writer = new AuthCookieWriter(jwtService, refreshTokens, mock(StoreIdLookup.class));
        ReflectionTestUtils.setField(writer, "frontendUrl", "https://vendora.example");
        ReflectionTestUtils.setField(writer, "cookieDomain", "vendora.example");
        handler = new OAuth2AuthenticationSuccessHandler(writer);
        ReflectionTestUtils.setField(handler, "frontendUrl", "https://vendora.example");
    }

    private Authentication authFor(User user) {
        Authentication a = mock(Authentication.class);
        when(a.getPrincipal()).thenReturn(new OAuth2UserPrincipal(user, Map.of()));
        return a;
    }

    private User user(boolean twoFactor) {
        User u = new User();
        u.setId(7L);
        u.setEmail("g@test.com");
        u.setRoleType(RoleType.INDIVIDUAL);
        u.setTwoFactorEnabled(twoFactor);
        return u;
    }

    @Test
    void user_with_2fa_gets_only_pending_cookie_and_twoFactor_redirect() throws Exception {
        User u = user(true);
        when(jwtService.generatePending2faToken(u)).thenReturn("pending.jwt.value");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authFor(u));

        List<String> cookies = response.getHeaders("Set-Cookie");
        assertEquals(1, cookies.size());
        String c = cookies.get(0);
        assertTrue(c.startsWith("pending_2fa=pending.jwt.value"), c);
        assertTrue(c.contains("HttpOnly") && c.contains("Secure") && c.contains("SameSite=Lax"), c);
        assertTrue(c.contains("Path=/api/auth") && c.contains("Max-Age=300") && c.contains("Domain=vendora.example"), c);
        assertEquals("https://vendora.example/oauth2/callback?twoFactor=required", response.getRedirectedUrl());
        verifyNoInteractions(refreshTokens);
        verify(jwtService, never()).generateAccessToken(any());
    }

    @Test
    void user_without_2fa_keeps_the_normal_cookies() throws Exception {
        User u = user(false);
        when(jwtService.generateAccessToken(u)).thenReturn("access");
        when(jwtService.generateRefreshTokenValue()).thenReturn("refresh");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, authFor(u));

        List<String> cookies = response.getHeaders("Set-Cookie");
        assertEquals(3, cookies.size());
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("access_token=")));
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("refresh_token=")));
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("user_meta=")));
        assertTrue(cookies.stream().noneMatch(c -> c.startsWith("pending_2fa=")));
        assertEquals("https://vendora.example/oauth2/callback?loginSuccess=true&role=INDIVIDUAL", response.getRedirectedUrl());
        verify(refreshTokens).revokeAllByUser(eq(u), any());
    }
}
