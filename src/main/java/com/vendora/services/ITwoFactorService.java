package com.vendora.services;

import com.vendora.dto.request.DtoTwoFactorDisableRequest;
import com.vendora.entities.User;
import com.vendora.dto.request.DtoTwoFactorEnableRequest;
import com.vendora.dto.response.DtoRecoveryCodesResponse;
import com.vendora.dto.response.DtoTwoFactorSetupResponse;
import com.vendora.dto.response.DtoTwoFactorStatusResponse;

public interface ITwoFactorService {

    DtoTwoFactorSetupResponse setup(String userEmail);

    DtoRecoveryCodesResponse enable(String userEmail, DtoTwoFactorEnableRequest request);

    DtoRecoveryCodesResponse regenerateRecoveryCodes(String userEmail, DtoTwoFactorEnableRequest request);

    void disable(String userEmail, DtoTwoFactorDisableRequest request);

    DtoTwoFactorStatusResponse getStatus(String userEmail);

    boolean verifyCode(String secret, String code);

    /** 6-digit TOTP, or a recovery code (consumed on success). */
    boolean verifyCodeOrRecovery(User user, String code);
}
