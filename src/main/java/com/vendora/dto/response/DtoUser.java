package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoUser extends BaseDto {
    private String email;
    private String roleType;
    private boolean isActive;
    private Long storeId;
}
