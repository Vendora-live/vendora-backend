package com.vendora.account.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DtoTwoFactorSetupResponse {
    private String qrImageUrl;
    private String secret;
}
