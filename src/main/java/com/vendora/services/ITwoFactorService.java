package com.vendora.services;

import com.vendora.dto.request.DtoTwoFactorDisableRequest;
import com.vendora.dto.request.DtoTwoFactorEnableRequest;
import com.vendora.dto.response.DtoTwoFactorSetupResponse;
import com.vendora.dto.response.DtoTwoFactorStatusResponse;

public interface ITwoFactorService {

    DtoTwoFactorSetupResponse setup(String userEmail);

    void enable(String userEmail, DtoTwoFactorEnableRequest request);

    void disable(String userEmail, DtoTwoFactorDisableRequest request);

    DtoTwoFactorStatusResponse getStatus(String userEmail);

    boolean verifyCode(String secret, String code);
}
