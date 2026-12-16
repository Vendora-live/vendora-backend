package com.vendora.account.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AuthRateLimitFilterTwoFactorTest {

    @SuppressWarnings("unchecked")
    private MockHttpServletResponse call(String uri, long count, FilterChain chain) throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenReturn(count);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new AuthRateLimitFilter(redis).doFilter(new MockHttpServletRequest("POST", uri), response, chain);
        return response;
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/auth/verify-totp", "/api/auth/mobile/verify-totp",
            "/api/users/2fa/disable", "/api/users/2fa/recovery-codes"})
    void two_factor_endpoints_block_the_sixth_attempt(String uri) throws Exception {
        FilterChain blocked = mock(FilterChain.class);
        assertEquals(429, call(uri, 6, blocked).getStatus());
        verifyNoInteractions(blocked);

        FilterChain allowed = mock(FilterChain.class);
        assertEquals(200, call(uri, 5, allowed).getStatus());
        verify(allowed).doFilter(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/auth/mobile/google", "/api/auth/mobile/web-handoff", "/api/auth/web-handoff"})
    void later_task_endpoints_are_limited_like_login(String uri) throws Exception {
        FilterChain blocked = mock(FilterChain.class);
        assertEquals(429, call(uri, 11, blocked).getStatus());
        verifyNoInteractions(blocked);

        FilterChain allowed = mock(FilterChain.class);
        assertEquals(200, call(uri, 10, allowed).getStatus());
    }

    /** Same shape as GlobalExceptionHandler: clients read exception.message / exception.errorKey. */
    @Test
    void blocked_response_uses_the_api_error_shape() throws Exception {
        JsonNode body = new ObjectMapper().readTree(
                call("/api/auth/verify-totp", 6, mock(FilterChain.class)).getContentAsString());

        assertEquals(429, body.path("status").asInt());
        assertEquals("TOO_MANY_ATTEMPTS", body.at("/exception/errorKey").asText());
        assertEquals("Too many attempts. Please try again in 5 minutes.", body.at("/exception/message").asText());
    }
}
