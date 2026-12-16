package com.vendora.insight.dto;

import com.vendora.shared.BaseDto;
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
