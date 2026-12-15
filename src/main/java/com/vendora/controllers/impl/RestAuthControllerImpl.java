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
import com.vendora.security.AuthCookieWriter;
import com.vendora.services.IAuthService;
import com.vendora.utils.RootEntity;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class RestAuthControllerImpl extends RestBaseController implements IRestAuthController {

    private final IAuthService authService;
    private final AuthCookieWriter cookieWriter;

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
        cookieWriter.setAuthCookies(response, auth);
        return ok(null);
    }

    @PostMapping("/verify-totp")
    @Override
    public RootEntity<Void> verifyTotp(@Valid @RequestBody DtoVerifyTotpRequest request,
                                       @CookieValue(value = "pending_2fa", required = false) String pendingCookie,
                                       HttpServletResponse response) {
        if ((request.getPendingToken() == null || request.getPendingToken().isBlank()) && pendingCookie != null) {
            request.setPendingToken(pendingCookie);
        }
        DtoAuthResponse auth = authService.verifyTotp(request);
        cookieWriter.setAuthCookies(response, auth);
        cookieWriter.clearPending(response);
        return ok();
    }

    @PostMapping("/refresh")
    @Override
    public RootEntity<Void> refresh(@CookieValue(value = "refresh_token", required = false) String refreshTokenValue, HttpServletResponse response) {
        if (refreshTokenValue == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No refresh token");
        }
        DtoAuthResponse auth = authService.refresh(refreshTokenValue);
        cookieWriter.setAuthCookies(response, auth);
        return ok();
    }

    @PostMapping("/logout")
    @Override
    public RootEntity<Void> logout(@CookieValue(value = "refresh_token", required = false) String refreshTokenValue,
                                   HttpServletResponse response) {
        if (refreshTokenValue != null) {
            authService.logout(refreshTokenValue);
        }
        cookieWriter.expireAll(response);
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
}
