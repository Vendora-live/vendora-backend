package com.vendora.account.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoTwoFactorEnableRequest {
    @NotBlank
    private String code;
}
