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
    private Long userId;
    private Long storeId;
    private String email;
    private String preferredTheme;
    private String preferredLanguage;
}
