package com.vendora.account.dto;

import lombok.Data;

@Data
public class DtoWebHandoffExchangeRequest {
    // Not @NotBlank on purpose: a missing/blank code is answered with HANDOFF_CODE_INVALID like any other bad code.
    private String code;
}
