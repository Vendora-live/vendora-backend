package com.vendora.controllers.impl;

import com.vendora.controllers.IRestTwoFactorController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoTwoFactorDisableRequest;
import com.vendora.dto.request.DtoTwoFactorEnableRequest;
import com.vendora.dto.response.DtoRecoveryCodesResponse;
import com.vendora.dto.response.DtoTwoFactorSetupResponse;
import com.vendora.dto.response.DtoTwoFactorStatusResponse;
import com.vendora.services.ITwoFactorService;
import com.vendora.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/2fa")
@RequiredArgsConstructor
public class RestTwoFactorControllerImpl extends RestBaseController implements IRestTwoFactorController {

    private final ITwoFactorService twoFactorService;

    @GetMapping("/setup")
    @Override
    public RootEntity<DtoTwoFactorSetupResponse> setup(Authentication auth) {
        return ok(twoFactorService.setup(auth.getName()));
    }

    @PostMapping("/enable")
    @Override
    public RootEntity<DtoRecoveryCodesResponse> enable(@Valid @RequestBody DtoTwoFactorEnableRequest request, Authentication auth) {
        return ok(twoFactorService.enable(auth.getName(), request));
    }

    @PostMapping("/recovery-codes")
    @Override
    public RootEntity<DtoRecoveryCodesResponse> regenerateRecoveryCodes(@Valid @RequestBody DtoTwoFactorEnableRequest request, Authentication auth) {
        return ok(twoFactorService.regenerateRecoveryCodes(auth.getName(), request));
    }

    @PostMapping("/disable")
    @Override
    public RootEntity<Void> disable(@Valid @RequestBody DtoTwoFactorDisableRequest request, Authentication auth) {
        twoFactorService.disable(auth.getName(), request);
        return ok();
    }

    @GetMapping("/status")
    @Override
    public RootEntity<DtoTwoFactorStatusResponse> getStatus(Authentication auth) {
        return ok(twoFactorService.getStatus(auth.getName()));
    }
}
