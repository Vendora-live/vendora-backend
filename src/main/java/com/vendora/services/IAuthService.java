package com.vendora.services;

import com.vendora.dto.request.DtoForgotPasswordRequest;
import com.vendora.dto.request.DtoLoginRequest;
import com.vendora.dto.request.DtoRegisterRequest;
import com.vendora.dto.request.DtoResendVerificationRequest;
import com.vendora.dto.request.DtoResetPasswordRequest;
import com.vendora.dto.request.DtoVerifyTotpRequest;
import com.vendora.dto.response.DtoAuthResponse;

public interface IAuthService {

    DtoAuthResponse login(DtoLoginRequest request);

    DtoAuthResponse loginWithGoogle(String idToken);

    void register(DtoRegisterRequest request);

    DtoAuthResponse refresh(String request);

    void logout(String refresh);

    void verifyEmail(String token);

    void resendVerification(DtoResendVerificationRequest request);

    void forgotPassword(DtoForgotPasswordRequest request);

    void resetPassword(DtoResetPasswordRequest request);

    DtoAuthResponse verifyTotp(DtoVerifyTotpRequest request);
}
