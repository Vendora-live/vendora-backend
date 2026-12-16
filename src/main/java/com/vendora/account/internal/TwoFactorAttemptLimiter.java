package com.vendora.account.internal;

import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Per-account cap on failed 2FA codes (the IP filter alone can be bypassed with many IPs). Fails open on Redis errors. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TwoFactorAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(5);
    private static final String KEY_PREFIX = "totp-fail:";

    private final StringRedisTemplate redis;

    public void assertNotLocked(String email) {
        try {
            String value = redis.opsForValue().get(KEY_PREFIX + email);
            if (value != null && Long.parseLong(value) >= MAX_FAILURES) {
                throw new BaseException(new ErrorMessage(MessageType.TOO_MANY_ATTEMPTS, null));
            }
        } catch (DataAccessException e) {
            log.warn("[2FA] Redis unavailable, skipping lock check: {}", e.getMessage());
        }
    }

    public void recordFailure(String email) {
        try {
            String key = KEY_PREFIX + email;
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, WINDOW);
            }
        } catch (DataAccessException e) {
            log.warn("[2FA] Redis unavailable, failure not counted: {}", e.getMessage());
        }
    }

    public void reset(String email) {
        try {
            redis.delete(KEY_PREFIX + email);
        } catch (DataAccessException e) {
            log.warn("[2FA] Redis unavailable, counter not reset: {}", e.getMessage());
        }
    }
}
