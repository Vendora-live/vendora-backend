package com.vendora.store.dto;

import com.vendora.shared.BaseDto;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoCorporateUpdate extends BaseDto {

    private Long userId;
    private String companyName;
    private String reason;
    private CorporateUpdateRequestStatus status;
    private String adminNote;
}
