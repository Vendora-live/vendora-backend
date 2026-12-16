package com.vendora.account.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.account.dto.DtoGoogleLoginRequest;
import com.vendora.account.dto.DtoLoginRequest;
import com.vendora.account.dto.DtoMobileLogoutRequest;
import com.vendora.account.dto.DtoMobileRefreshRequest;
import com.vendora.account.dto.DtoVerifyTotpRequest;
import com.vendora.account.dto.DtoAuthResponse;
import com.vendora.account.IAuthService;
import com.vendora.shared.utils.RootEntity;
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
