package com.vendora.controllers.impl;

import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoGoogleLoginRequest;
import com.vendora.dto.request.DtoLoginRequest;
import com.vendora.dto.request.DtoMobileLogoutRequest;
import com.vendora.dto.request.DtoMobileRefreshRequest;
import com.vendora.dto.request.DtoVerifyTotpRequest;
import com.vendora.dto.response.DtoAuthResponse;
import com.vendora.services.IAuthService;
import com.vendora.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/mobile")
@RequiredArgsConstructor
public class RestMobileAuthControllerImpl extends RestBaseController {

    private final IAuthService authService;

    @PostMapping("/login")
    public RootEntity<DtoAuthResponse> login(@Valid @RequestBody DtoLoginRequest request) {
        DtoAuthResponse auth = authService.login(request);
        return ok(auth);
    }

    @PostMapping("/refresh")
    public RootEntity<DtoAuthResponse> refresh(@Valid @RequestBody DtoMobileRefreshRequest request) {
        DtoAuthResponse auth = authService.refresh(request.getRefreshToken());
        return ok(auth);
    }

    @PostMapping("/logout")
    public RootEntity<Void> logout(@Valid @RequestBody DtoMobileLogoutRequest request) {
        authService.logout(request.getRefreshToken());
        return ok();
    }

    @PostMapping("/verify-totp")
    public RootEntity<DtoAuthResponse> verifyTotp(@Valid @RequestBody DtoVerifyTotpRequest request) {
        DtoAuthResponse auth = authService.verifyTotp(request);
        return ok(auth);
    }

    @PostMapping("/google")
    public RootEntity<DtoAuthResponse> google(@Valid @RequestBody DtoGoogleLoginRequest request) {
        DtoAuthResponse auth = authService.loginWithGoogle(request.getIdToken());
        return ok(auth);
    }
}
