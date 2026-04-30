package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoAuditLog extends BaseDto {
    private Long userId;
    private String userRole;
    private String action;
    private String details;
}
