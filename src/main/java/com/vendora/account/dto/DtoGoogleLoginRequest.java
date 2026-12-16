package com.vendora.account.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoGoogleLoginRequest {
    @NotBlank
    private String idToken;
}
