package com.vendora.controllers;

import com.vendora.dto.request.DtoTwoFactorDisableRequest;
import com.vendora.dto.request.DtoTwoFactorEnableRequest;
import com.vendora.dto.response.DtoRecoveryCodesResponse;
import com.vendora.dto.response.DtoTwoFactorSetupResponse;
import com.vendora.dto.response.DtoTwoFactorStatusResponse;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.Authentication;

public interface IRestTwoFactorController {

    RootEntity<DtoTwoFactorSetupResponse> setup(Authentication auth);

    RootEntity<DtoRecoveryCodesResponse> enable(DtoTwoFactorEnableRequest request, Authentication auth);

    RootEntity<DtoRecoveryCodesResponse> regenerateRecoveryCodes(DtoTwoFactorEnableRequest request, Authentication auth);

    RootEntity<Void> disable(DtoTwoFactorDisableRequest request, Authentication auth);

    RootEntity<DtoTwoFactorStatusResponse> getStatus(Authentication auth);
}
