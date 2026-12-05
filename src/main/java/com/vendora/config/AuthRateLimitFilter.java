package com.vendora.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

@Component
@RequiredArgsConstructor
@Slf4j
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private final StringRedisTemplate redisTemplate;

    private static final String KEY_PREFIX = "rate_limit:auth:";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        RateLimitRule rule = resolveRule(request.getRequestURI());
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String ip = extractIp(request);
        String key = KEY_PREFIX + rule.endpoint() + ":" + ip;

        Long count;
        try {
            count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1) {
                redisTemplate.expire(key, rule.window());
            }
        } catch (DataAccessException e) {
            // Fail open: rate limiting is a safeguard, an outage must not block logins.
            log.warn("[RateLimit] Redis unavailable, skipping limit for {}: {}", rule.endpoint(), e.getMessage());
            filterChain.doFilter(request, response);
            return;
        }

        if (count != null && count > rule.maxRequests()) {
            log.warn("[RateLimit] {} blocked — endpoint: {}, count: {}", ip, rule.endpoint(), count);
            response.setStatus(429);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(
                    "{\"error\": \"" + rule.message() + "\", \"status\": 429}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private RateLimitRule resolveRule(String uri) {
        return switch (uri) {
            case "/api/auth/login" ->
                    new RateLimitRule("login", 10, Duration.ofMinutes(5),
                            "Too many login attempts. Please try again in 5 minutes.");
            case "/api/auth/forgot-password" ->
                    new RateLimitRule("forgot-password", 5, Duration.ofMinutes(15),
                            "Too many password reset requests. Please try again in 15 minutes.");
            case "/api/auth/resend-verification" ->
                    new RateLimitRule("resend-verification", 5, Duration.ofMinutes(15),
                            "Too many verification requests. Please try again in 15 minutes.");
            case "/api/auth/register" ->
                    new RateLimitRule("register", 10, Duration.ofHours(1),
                            "Too many registration attempts. Please try again in 1 hour.");
            default -> null;
        };
    }

    // nginx arkasında çalıştığı için X-Forwarded-For'a önce bak
    private String extractIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private record RateLimitRule(String endpoint, int maxRequests, Duration window, String message) {}
}
