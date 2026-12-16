package com.vendora.account;

import com.vendora.account.dto.DtoForgotPasswordRequest;
import com.vendora.account.dto.DtoLoginRequest;
import com.vendora.account.dto.DtoRegisterRequest;
import com.vendora.account.dto.DtoResendVerificationRequest;
import com.vendora.account.dto.DtoResetPasswordRequest;
import com.vendora.account.dto.DtoVerifyTotpRequest;
import com.vendora.account.dto.DtoAuthResponse;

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
