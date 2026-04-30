package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import com.vendora.enums.CorporateUpdateRequestStatus;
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
