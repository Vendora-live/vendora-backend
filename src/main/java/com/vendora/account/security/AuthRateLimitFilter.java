package com.vendora.account.security;

import com.vendora.shared.exception.MessageType;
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
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.time.Duration;

@Component
@RequiredArgsConstructor
@Slf4j
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private final StringRedisTemplate redisTemplate;

    private static final String KEY_PREFIX = "rate_limit:auth:";
    // decoded path, so "/api/auth/verify-tot%70" cannot dodge the rules
    private static final UrlPathHelper PATH_HELPER = new UrlPathHelper();

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        RateLimitRule rule = resolveRule(PATH_HELPER.getPathWithinApplication(request));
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
                    // same shape as GlobalExceptionHandler, so clients can show the message
                    "{\"status\": 429, \"exception\": {\"message\": \"" + rule.message()
                            + "\", \"errorKey\": \"" + MessageType.TOO_MANY_ATTEMPTS.name() + "\"}}"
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
            case "/api/auth/mobile/login" ->
                    new RateLimitRule("mobile-login", 10, Duration.ofMinutes(5),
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
            // 6-digit codes: 5 tries per 5 minutes and IP, otherwise brute-forceable
            case "/api/auth/verify-totp" -> twoFactorRule("verify-totp");
            case "/api/auth/mobile/verify-totp" -> twoFactorRule("mobile-verify-totp");
            case "/api/users/2fa/disable" -> twoFactorRule("2fa-disable");
            case "/api/users/2fa/recovery-codes" -> twoFactorRule("2fa-recovery-codes");
            case "/api/auth/mobile/google" ->
                    new RateLimitRule("mobile-google", 10, Duration.ofMinutes(5),
                            "Too many sign-in attempts. Please try again in 5 minutes.");
            case "/api/auth/mobile/web-handoff" ->
                    new RateLimitRule("mobile-web-handoff", 10, Duration.ofMinutes(5),
                            "Too many requests. Please try again in 5 minutes.");
            case "/api/auth/web-handoff" ->
                    new RateLimitRule("web-handoff", 10, Duration.ofMinutes(5),
                            "Too many requests. Please try again in 5 minutes.");
            default -> null;
        };
    }

    private RateLimitRule twoFactorRule(String endpoint) {
        return new RateLimitRule(endpoint, 5, Duration.ofMinutes(5),
                "Too many attempts. Please try again in 5 minutes.");
    }

    // nginx overwrites X-Real-IP with $remote_addr; X-Forwarded-For is client-controlled and never parsed.
    private String extractIp(HttpServletRequest request) {
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private record RateLimitRule(String endpoint, int maxRequests, Duration window, String message) {}
}
