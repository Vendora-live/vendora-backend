package com.vendora.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoGoogleLoginRequest {
    @NotBlank
    private String idToken;
}
