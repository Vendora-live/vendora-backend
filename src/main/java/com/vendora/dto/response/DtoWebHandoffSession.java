package com.vendora.dto.response;

import com.vendora.enums.RoleType;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DtoWebHandoffSession {
    private RoleType role;
}
