package com.vendora.config;

import com.vendora.entities.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * AV-09 (Object Enumeration) saldırısına karşı rate limiting.
 * Kullanıcı başına dakikada max 10 AI isteği.
 * Redis tabanlı — sunucu restart'larında sıfırlanmaz.
 */
@Component
@RequiredArgsConstructor
public class AiRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_REQUESTS_PER_MINUTE = 10;
    private static final String KEY_PREFIX = "rate_limit:ai:";

    private final StringRedisTemplate redisTemplate;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (!request.getRequestURI().startsWith("/api/ai/")) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof User currentUser)) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = KEY_PREFIX + currentUser.getId();

        Long count = redisTemplate.opsForValue().increment(key);

        // İlk istek: TTL'i 60 saniye olarak ayarla
        if (count != null && count == 1) {
            redisTemplate.expire(key, Duration.ofMinutes(1));
        }

        if (count != null && count > MAX_REQUESTS_PER_MINUTE) {
            response.setStatus(429);
            response.setContentType("application/json");
            response.getWriter().write(
                "{\"error\": \"Rate limit exceeded. Max 10 requests per minute.\", \"status\": 429}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }
}
