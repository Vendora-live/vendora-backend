package com.vendora.account.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoMobileLogoutRequest {
    @NotBlank
    private String refreshToken;
}
