package com.vendora.account.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DtoTwoFactorStatusResponse {
    private boolean enabled;
    private int recoveryCodesLeft;
}
