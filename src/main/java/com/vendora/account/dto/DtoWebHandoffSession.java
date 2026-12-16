package com.vendora.account.dto;

import com.vendora.account.domain.RoleType;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DtoWebHandoffSession {
    private RoleType role;
}
