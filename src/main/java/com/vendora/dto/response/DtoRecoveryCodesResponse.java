package com.vendora.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class DtoRecoveryCodesResponse {
    private List<String> recoveryCodes;
}
