package com.vendora.services;

import com.vendora.exception.BaseException;
import com.vendora.exception.MessageType;
import com.vendora.services.impl.TwoFactorAttemptLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TwoFactorAttemptLimiterTest {

    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> ops = mock(ValueOperations.class);
    TwoFactorAttemptLimiter limiter = new TwoFactorAttemptLimiter(redis);

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(ops);
    }

    @Test
    void allows_attempts_below_five_failures() {
        when(ops.get("totp-fail:a@b.com")).thenReturn("4");
        assertDoesNotThrow(() -> limiter.assertNotLocked("a@b.com"));
    }

    @Test
    void rejects_after_five_failures() {
        when(ops.get("totp-fail:a@b.com")).thenReturn("5");
        BaseException ex = assertThrows(BaseException.class, () -> limiter.assertNotLocked("a@b.com"));
        assertEquals(MessageType.TOO_MANY_ATTEMPTS, ex.getMessageType());
    }

    @Test
    void first_failure_starts_a_five_minute_window() {
        when(ops.increment("totp-fail:a@b.com")).thenReturn(1L);
        limiter.recordFailure("a@b.com");
        verify(redis).expire("totp-fail:a@b.com", Duration.ofMinutes(5));
    }

    @Test
    void later_failures_do_not_extend_the_window() {
        when(ops.increment("totp-fail:a@b.com")).thenReturn(2L);
        limiter.recordFailure("a@b.com");
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    void reset_deletes_the_counter() {
        limiter.reset("a@b.com");
        verify(redis).delete("totp-fail:a@b.com");
    }

    @Test
    void fails_open_when_redis_is_down() {
        when(ops.get(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        when(ops.increment(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        when(redis.delete(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        assertDoesNotThrow(() -> limiter.assertNotLocked("a@b.com"));
        assertDoesNotThrow(() -> limiter.recordFailure("a@b.com"));
        assertDoesNotThrow(() -> limiter.reset("a@b.com"));
    }
}
