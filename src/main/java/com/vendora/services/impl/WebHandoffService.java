package com.vendora.services.impl;

import com.vendora.entities.User;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;

/** Single-use, 60 s codes that let a signed-in mobile session open the web panel. Only the SHA-256 of a code is stored. */
@Service
@RequiredArgsConstructor
public class WebHandoffService {

    static final String KEY_PREFIX = "handoff:";
    static final Duration TTL = Duration.ofSeconds(60);

    private final StringRedisTemplate redis;
    private final UserRepository userRepository;
    private final SecureRandom random = new SecureRandom();

    public String create(User user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(KEY_PREFIX + sha256Hex(code), String.valueOf(user.getId()), TTL);
        return code;
    }

    /** Consumes the code atomically (GETDEL): a second call with the same code always fails. */
    public User exchange(String code) {
        if (code == null || code.isBlank()) {
            throw invalid();
        }
        String userId = redis.opsForValue().getAndDelete(KEY_PREFIX + sha256Hex(code));
        if (userId == null) {
            throw invalid();
        }
        return userRepository.findById(Long.valueOf(userId))
                .filter(User::isActive)
                .orElseThrow(WebHandoffService::invalid);
    }

    private static BaseException invalid() {
        return new BaseException(new ErrorMessage(MessageType.HANDOFF_CODE_INVALID, null));
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
