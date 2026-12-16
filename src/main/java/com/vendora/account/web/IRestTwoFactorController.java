package com.vendora.account.web;

import com.vendora.account.dto.DtoTwoFactorDisableRequest;
import com.vendora.account.dto.DtoTwoFactorEnableRequest;
import com.vendora.account.dto.DtoRecoveryCodesResponse;
import com.vendora.account.dto.DtoTwoFactorSetupResponse;
import com.vendora.account.dto.DtoTwoFactorStatusResponse;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.Authentication;

public interface IRestTwoFactorController {

    RootEntity<DtoTwoFactorSetupResponse> setup(Authentication auth);

    RootEntity<DtoRecoveryCodesResponse> enable(DtoTwoFactorEnableRequest request, Authentication auth);

    RootEntity<DtoRecoveryCodesResponse> regenerateRecoveryCodes(DtoTwoFactorEnableRequest request, Authentication auth);

    RootEntity<Void> disable(DtoTwoFactorDisableRequest request, Authentication auth);

    RootEntity<DtoTwoFactorStatusResponse> getStatus(Authentication auth);
}
