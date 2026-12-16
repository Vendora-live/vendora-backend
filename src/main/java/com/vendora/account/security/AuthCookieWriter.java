package com.vendora.account.security;

import com.vendora.account.StoreIdLookup;
import com.vendora.account.dto.DtoAuthResponse;
import com.vendora.account.domain.RefreshToken;
import com.vendora.account.domain.User;
import com.vendora.account.domain.RoleType;
import com.vendora.account.internal.RefreshTokenRepository;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;

/**
 * Single place that writes the web auth cookies (access_token, refresh_token, user_meta, pending_2fa).
 * <ul>
 *   <li>{@link #setAuthCookies} — tokens already issued by the auth service (password login, refresh): Secure + SameSite=Strict.</li>
 *   <li>{@link #writeLogin} / {@link #writePending2fa} — redirect-style logins (OAuth2, mobile handoff): SameSite=Lax,
 *       Secure when the frontend runs on https.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class AuthCookieWriter {

    private final JwtService jwtService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final StoreIdLookup storeIdLookup;

    @Value("${app.mail.base-url:http://localhost:4200}")
    private String frontendUrl;

    @Value("${app.cookie.domain:}")
    private String cookieDomain;

    /** Issues a fresh refresh token (revoking the old ones) and writes the three login cookies. */
    public void writeLogin(HttpServletResponse response, User user) {
        writeLogin(response, user, true);
    }

    /** {@code revokeOthers=false} for the mobile -> web handoff: the app's own session must survive. */
    public void writeLogin(HttpServletResponse response, User user, boolean revokeOthers) {
        if (revokeOthers) {
            refreshTokenRepository.revokeAllByUser(user, LocalDateTime.now());
        }

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(jwtService.generateRefreshTokenValue());
        refreshToken.setUser(user);
        refreshToken.setExpiresAt(jwtService.getRefreshTokenExpiry());
        refreshTokenRepository.save(refreshToken);

        boolean secure = frontendUrl.startsWith("https");
        Long storeId = user.getRoleType() == RoleType.CORPORATE
                ? storeIdLookup.findStoreId(user.getId()).orElse(null) : null;
        write(response, access(jwtService.generateAccessToken(user), secure, "Lax"));
        write(response, refresh(refreshToken.getToken(), secure, "Lax"));
        write(response, meta(user.getId(), user.getEmail(), user.getRoleType(), user.getPreferredTheme(),
                user.getPreferredLanguage(), storeId, secure, "Lax"));
    }

    public void writePending2fa(HttpServletResponse response, User user) {
        write(response, base("pending_2fa", jwtService.generatePending2faToken(user), frontendUrl.startsWith("https"), "Lax")
                .httpOnly(true)
                .path("/api/auth")
                .maxAge(Duration.ofSeconds(300))
                .build());
    }

    public void setAuthCookies(HttpServletResponse response, DtoAuthResponse auth) {
        write(response, access(auth.getAccessToken(), true, "Strict"));
        write(response, refresh(auth.getRefreshToken(), true, "Strict"));
        write(response, meta(auth.getUserId(), auth.getEmail(), auth.getRole(), auth.getPreferredTheme(),
                auth.getPreferredLanguage(), auth.getStoreId(), true, "Strict"));
    }

    public void clearPending(HttpServletResponse response) {
        write(response, base("pending_2fa", "", true, "Strict")
                .httpOnly(true)
                .path("/api/auth")
                .maxAge(Duration.ZERO)
                .build());
    }

    public void expireAll(HttpServletResponse response) {
        for (String name : new String[]{"access_token", "refresh_token", "user_meta"}) {
            write(response, base(name, "", true, "Strict")
                    .httpOnly(!"user_meta".equals(name))
                    .path("refresh_token".equals(name) ? "/api/auth/refresh" : "/")
                    .maxAge(Duration.ZERO)
                    .build());
        }
    }

    private ResponseCookie access(String token, boolean secure, String sameSite) {
        return base("access_token", token, secure, sameSite)
                .httpOnly(true).path("/").maxAge(Duration.ofMinutes(15)).build();
    }

    private ResponseCookie refresh(String token, boolean secure, String sameSite) {
        return base("refresh_token", token, secure, sameSite)
                .httpOnly(true).path("/api/auth/refresh").maxAge(Duration.ofDays(7)).build();
    }

    private ResponseCookie meta(Long userId, String email, RoleType role, String theme, String language,
                                Long storeId, boolean secure, String sameSite) {
        String storeIdPart = storeId != null ? ",\"storeId\":" + storeId : "";
        String json = String.format(
                "{\"userId\":%d,\"email\":\"%s\",\"role\":\"%s\",\"theme\":\"%s\",\"language\":\"%s\"%s}",
                userId, email, role.name(), theme, language, storeIdPart);
        String encoded = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return base("user_meta", encoded, secure, sameSite)
                .httpOnly(false).path("/").maxAge(Duration.ofDays(30)).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String name, String value, boolean secure, String sameSite) {
        ResponseCookie.ResponseCookieBuilder b = ResponseCookie.from(name, value)
                .secure(secure)
                .sameSite(sameSite);
        if (!cookieDomain.isBlank()) {
            b.domain(cookieDomain);
        }
        return b;
    }

    private void write(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
