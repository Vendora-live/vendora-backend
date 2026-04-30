package com.vendora.dto.response;

import com.vendora.enums.RoleType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DtoAuthResponse {
    private String accessToken;
    private String refreshToken;
    private RoleType role;
}
