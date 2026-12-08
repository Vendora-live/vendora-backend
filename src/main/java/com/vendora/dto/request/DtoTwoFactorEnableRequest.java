package com.vendora.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoTwoFactorEnableRequest {
    @NotBlank
    private String code;
}
