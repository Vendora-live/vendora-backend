package com.vendora.account.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.account.dto.DtoTwoFactorDisableRequest;
import com.vendora.account.dto.DtoTwoFactorEnableRequest;
import com.vendora.account.dto.DtoRecoveryCodesResponse;
import com.vendora.account.dto.DtoTwoFactorSetupResponse;
import com.vendora.account.dto.DtoTwoFactorStatusResponse;
import com.vendora.account.ITwoFactorService;
import com.vendora.shared.utils.RootEntity;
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
