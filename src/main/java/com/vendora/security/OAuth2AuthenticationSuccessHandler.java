package com.vendora.security;

import com.vendora.entities.RefreshToken;
import com.vendora.entities.User;
import com.vendora.enums.RoleType;
import com.vendora.repositories.RefreshTokenRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;

@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final JwtService jwtService;
    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${app.mail.base-url:http://localhost:4200}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2UserPrincipal principal = (OAuth2UserPrincipal) authentication.getPrincipal();
        User user = principal.getUser();

        refreshTokenRepository.revokeAllByUser(user, LocalDateTime.now());

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(jwtService.generateRefreshTokenValue());
        refreshToken.setUser(user);
        refreshToken.setExpiresAt(jwtService.getRefreshTokenExpiry());
        refreshTokenRepository.save(refreshToken);

        boolean isSecure = frontendUrl.startsWith("https");
        String accessToken = jwtService.generateAccessToken(user);

        // access_token — HttpOnly
        ResponseCookie accessCookie = ResponseCookie.from("access_token", accessToken)
                .httpOnly(true)
                .secure(isSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofMinutes(15))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());

        // refresh_token — HttpOnly, restricted path
        ResponseCookie refreshCookie = ResponseCookie.from("refresh_token", refreshToken.getToken())
                .httpOnly(true)
                .secure(isSecure)
                .sameSite("Lax")
                .path("/api/auth/refresh")
                .maxAge(Duration.ofDays(7))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());

        // user_meta — readable by JS, contains role/prefs
        Long storeId = null;
        if (user.getRoleType() == RoleType.CORPORATE && user.getStore() != null) {
            storeId = user.getStore().getId();
        }
        String storeIdPart = storeId != null ? ",\"storeId\":" + storeId : "";
        String json = String.format(
                "{\"userId\":%d,\"email\":\"%s\",\"role\":\"%s\",\"theme\":\"%s\",\"language\":\"%s\"%s}",
                user.getId(), user.getEmail(), user.getRoleType().name(),
                user.getPreferredTheme(), user.getPreferredLanguage(), storeIdPart
        );
        String encoded = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        ResponseCookie metaCookie = ResponseCookie.from("user_meta", encoded)
                .httpOnly(false)
                .secure(isSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofDays(30))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, metaCookie.toString());

        // No token in URL — just signal success and role for navigation
        response.sendRedirect(frontendUrl + "/oauth2/callback?loginSuccess=true&role=" + user.getRoleType().name());
    }
}
