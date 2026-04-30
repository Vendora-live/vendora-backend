package com.vendora.controllers;

import com.vendora.dto.request.DtoForgotPasswordRequest;
import com.vendora.dto.request.DtoLoginRequest;
import com.vendora.dto.request.DtoRegisterRequest;
import com.vendora.dto.request.DtoResetPasswordRequest;
import com.vendora.dto.response.DtoAuthResponse;
import com.vendora.utils.RootEntity;
import jakarta.servlet.http.HttpServletResponse;

public interface IRestAuthController {

    RootEntity<String> register(DtoRegisterRequest request);

    RootEntity<DtoAuthResponse> login(DtoLoginRequest request, HttpServletResponse response);

    RootEntity<DtoAuthResponse> refresh(String request, HttpServletResponse response);

    RootEntity<Void> logout(String request, HttpServletResponse response);

    RootEntity<String> verifyEmail(String token);

    RootEntity<String> forgotPassword(DtoForgotPasswordRequest request);

    RootEntity<String> resetPassword(DtoResetPasswordRequest request);
}
