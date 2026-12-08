package com.vendora.controllers.impl;

import com.vendora.controllers.IRestAuthController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoForgotPasswordRequest;
import com.vendora.dto.request.DtoLoginRequest;
import com.vendora.dto.request.DtoRegisterRequest;
import com.vendora.dto.request.DtoResendVerificationRequest;
import com.vendora.dto.request.DtoResetPasswordRequest;
import com.vendora.dto.request.DtoVerifyTotpRequest;
import com.vendora.dto.response.DtoAuthResponse;
import com.vendora.services.IAuthService;
import com.vendora.utils.RootEntity;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class RestAuthControllerImpl extends RestBaseController implements IRestAuthController {

    private final IAuthService authService;

    @Value("${app.cookie.domain:}")
    private String cookieDomain;

    @PostMapping("/register")
    @Override
    public RootEntity<String> register(@Valid @RequestBody DtoRegisterRequest request) {
        authService.register(request);
        return ok("Verification email sent. Please check your inbox.");
    }

    @PostMapping("/login")
    @Override
    public RootEntity<DtoAuthResponse> login(@Valid @RequestBody DtoLoginRequest request, HttpServletResponse response) {
        DtoAuthResponse auth = authService.login(request);
        if (auth.isRequiresTwoFactor()) {
            return ok(auth);
        }
        setAuthCookies(response, auth);
        return ok(null);
    }

    @PostMapping("/verify-totp")
    @Override
    public RootEntity<Void> verifyTotp(@Valid @RequestBody DtoVerifyTotpRequest request, HttpServletResponse response) {
        DtoAuthResponse auth = authService.verifyTotp(request);
        setAuthCookies(response, auth);
        return ok();
    }

    @PostMapping("/refresh")
    @Override
    public RootEntity<Void> refresh(@CookieValue(value = "refresh_token", required = false) String refreshTokenValue, HttpServletResponse response) {
        if (refreshTokenValue == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No refresh token");
        }
        DtoAuthResponse auth = authService.refresh(refreshTokenValue);
        setAuthCookies(response, auth);
        return ok();
    }

    @PostMapping("/logout")
    @Override
    public RootEntity<Void> logout(@CookieValue(value = "refresh_token", required = false) String refreshTokenValue,
                                   HttpServletResponse response) {
        if (refreshTokenValue != null) {
            authService.logout(refreshTokenValue);
        }
        expireAllAuthCookies(response);
        return ok();
    }

    @GetMapping("/verify-email")
    @Override
    public RootEntity<String> verifyEmail(@Valid @RequestParam String token) {
        authService.verifyEmail(token);
        return ok("Email verified successfully. You can now login.");
    }

    @PostMapping("/resend-verification")
    @Override
    public RootEntity<String> resendVerification(@Valid @RequestBody DtoResendVerificationRequest request) {
        authService.resendVerification(request);
        return ok("If this email is registered and not yet verified, a verification link has been sent.");
    }

    @PostMapping("/forgot-password")
    @Override
    public RootEntity<String> forgotPassword(@Valid @RequestBody DtoForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return ok("If this email exists, a reset link has been sent.");
    }

    @PostMapping("/reset-password")
    @Override
    public RootEntity<String> resetPassword(@Valid @RequestBody DtoResetPasswordRequest request) {
        authService.resetPassword(request);
        return ok("Password reset successfully. You can now login.");
    }

    // ── Cookie helpers ────────────────────────────────────────────────────────

    private void setAuthCookies(HttpServletResponse response, DtoAuthResponse auth) {
        setAccessTokenCookie(response, auth.getAccessToken());
        setRefreshTokenCookie(response, auth.getRefreshToken());
        setUserMetaCookie(response, auth);
    }

    private ResponseCookie.ResponseCookieBuilder base(String name, String value) {
        ResponseCookie.ResponseCookieBuilder b = ResponseCookie.from(name, value)
                .secure(true)
                .sameSite("Strict");
        if (!cookieDomain.isBlank()) {
            b.domain(cookieDomain);
        }
        return b;
    }

    private void setAccessTokenCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = base("access_token", token)
                .httpOnly(true)
                .path("/")
                .maxAge(Duration.ofMinutes(15))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void setRefreshTokenCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = base("refresh_token", token)
                .httpOnly(true)
                .path("/api/auth/refresh")
                .maxAge(Duration.ofDays(7))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void setUserMetaCookie(HttpServletResponse response, DtoAuthResponse auth) {
        String storeIdPart = auth.getStoreId() != null ? ",\"storeId\":" + auth.getStoreId() : "";
        String json = String.format(
                "{\"userId\":%d,\"email\":\"%s\",\"role\":\"%s\",\"theme\":\"%s\",\"language\":\"%s\"%s}",
                auth.getUserId(),
                auth.getEmail(),
                auth.getRole().name(),
                auth.getPreferredTheme(),
                auth.getPreferredLanguage(),
                storeIdPart
        );
        String encoded = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        ResponseCookie cookie = base("user_meta", encoded)
                .httpOnly(false)
                .path("/")
                .maxAge(Duration.ofDays(30))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void expireAllAuthCookies(HttpServletResponse response) {
        for (String name : new String[]{"access_token", "refresh_token", "user_meta"}) {
            String path = "refresh_token".equals(name) ? "/api/auth/refresh" : "/";
            boolean httpOnly = !"user_meta".equals(name);
            ResponseCookie cookie = base(name, "")
                    .httpOnly(httpOnly)
                    .path(path)
                    .maxAge(Duration.ZERO)
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
    }
}
