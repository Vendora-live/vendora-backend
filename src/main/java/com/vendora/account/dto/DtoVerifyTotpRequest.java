package com.vendora.account.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoVerifyTotpRequest {
    /** Optional on web: falls back to the HttpOnly pending_2fa cookie. */
    private String pendingToken;
    @NotBlank
    private String code;
}
