package com.vendora.account.dto;

import com.vendora.account.domain.RoleType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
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
    private boolean requiresTwoFactor;
    private String twoFactorPendingToken;

    public DtoAuthResponse(String accessToken, String refreshToken, RoleType role, Long userId,
                           Long storeId, String email, String preferredTheme, String preferredLanguage) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.role = role;
        this.userId = userId;
        this.storeId = storeId;
        this.email = email;
        this.preferredTheme = preferredTheme;
        this.preferredLanguage = preferredLanguage;
    }

    public static DtoAuthResponse pending2fa(String pendingToken) {
        DtoAuthResponse r = new DtoAuthResponse();
        r.requiresTwoFactor = true;
        r.twoFactorPendingToken = pendingToken;
        return r;
    }
}
