package com.vendora.account.web;

import com.vendora.account.dto.DtoForgotPasswordRequest;
import com.vendora.account.dto.DtoLoginRequest;
import com.vendora.account.dto.DtoRegisterRequest;
import com.vendora.account.dto.DtoResendVerificationRequest;
import com.vendora.account.dto.DtoResetPasswordRequest;
import com.vendora.account.dto.DtoVerifyTotpRequest;
import com.vendora.account.dto.DtoAuthResponse;
import com.vendora.shared.utils.RootEntity;
import jakarta.servlet.http.HttpServletResponse;

public interface IRestAuthController {

    RootEntity<String> register(DtoRegisterRequest request);

    RootEntity<DtoAuthResponse> login(DtoLoginRequest request, HttpServletResponse response);

    RootEntity<Void> verifyTotp(DtoVerifyTotpRequest request, String pendingCookie, HttpServletResponse response);

    RootEntity<Void> refresh(String refreshTokenValue, HttpServletResponse response);

    RootEntity<Void> logout(String refreshTokenValue, HttpServletResponse response);

    RootEntity<String> verifyEmail(String token);

    RootEntity<String> resendVerification(DtoResendVerificationRequest request);

    RootEntity<String> forgotPassword(DtoForgotPasswordRequest request);

    RootEntity<String> resetPassword(DtoResetPasswordRequest request);
}
