package com.vendora.account.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AuthRateLimitFilterResendTest {

    @SuppressWarnings("unchecked")
    private MockHttpServletResponse call(long count, FilterChain chain) throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenReturn(count);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new AuthRateLimitFilter(redis).doFilter(
                new MockHttpServletRequest("POST", "/api/auth/resend-verification"), response, chain);
        return response;
    }

    @Test
    void resend_verification_is_blocked_with_429_after_five_requests() throws Exception {
        FilterChain chain = mock(FilterChain.class);

        assertEquals(429, call(6, chain).getStatus());
        verifyNoInteractions(chain);
    }

    @Test
    void resend_verification_passes_under_the_limit() throws Exception {
        FilterChain chain = mock(FilterChain.class);

        assertEquals(200, call(5, chain).getStatus());
        verify(chain).doFilter(any(), any());
    }
}
