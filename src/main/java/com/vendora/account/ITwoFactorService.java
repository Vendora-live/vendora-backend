package com.vendora.account;

import com.vendora.account.dto.DtoTwoFactorDisableRequest;
import com.vendora.account.domain.User;
import com.vendora.account.dto.DtoTwoFactorEnableRequest;
import com.vendora.account.dto.DtoRecoveryCodesResponse;
import com.vendora.account.dto.DtoTwoFactorSetupResponse;
import com.vendora.account.dto.DtoTwoFactorStatusResponse;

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
