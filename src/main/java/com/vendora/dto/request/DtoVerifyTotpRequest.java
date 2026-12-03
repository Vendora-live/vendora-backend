package com.vendora.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoVerifyTotpRequest {
    @NotBlank
    private String pendingToken;
    @NotBlank
    private String code;
}
