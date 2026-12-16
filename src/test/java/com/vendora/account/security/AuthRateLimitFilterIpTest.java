package com.vendora.account.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AuthRateLimitFilterIpTest {

    private ValueOperations<String, String> ops;
    private AuthRateLimitFilter filter;

    @SuppressWarnings("unchecked")
    private void setUp() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment(anyString())).thenReturn(1L);
        filter = new AuthRateLimitFilter(redis);
    }

    private String keyFor(MockHttpServletRequest request) throws Exception {
        setUp();
        filter.doFilter(request, new MockHttpServletResponse(), mock(FilterChain.class));
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(ops).increment(key.capture());
        return key.getValue();
    }

    @Test
    void client_ip_is_x_real_ip_and_x_forwarded_for_is_ignored() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.addHeader("X-Real-IP", "203.0.113.7");
        req.addHeader("X-Forwarded-For", "6.6.6.6, 203.0.113.7");
        assertTrue(keyFor(req).endsWith(":203.0.113.7"));
    }

    @Test
    void different_spoofed_forwarded_for_values_share_one_counter() throws Exception {
        MockHttpServletRequest a = new MockHttpServletRequest("POST", "/api/auth/login");
        a.addHeader("X-Real-IP", "203.0.113.7");
        a.addHeader("X-Forwarded-For", "1.1.1.1");
        MockHttpServletRequest b = new MockHttpServletRequest("POST", "/api/auth/login");
        b.addHeader("X-Real-IP", "203.0.113.7");
        b.addHeader("X-Forwarded-For", "2.2.2.2");
        assertEquals(keyFor(a), keyFor(b));
    }

    @Test
    void falls_back_to_remote_addr_without_x_real_ip() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.setRemoteAddr("198.51.100.9");
        req.addHeader("X-Forwarded-For", "6.6.6.6");
        assertTrue(keyFor(req).endsWith(":198.51.100.9"));
    }

    @Test
    void percent_encoded_path_still_counts() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/verify-tot%70");
        req.setRemoteAddr("198.51.100.9");
        assertEquals("rate_limit:auth:verify-totp:198.51.100.9", keyFor(req));
    }
}
