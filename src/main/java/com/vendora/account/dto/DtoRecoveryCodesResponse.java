package com.vendora.account.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class DtoRecoveryCodesResponse {
    private List<String> recoveryCodes;
}
