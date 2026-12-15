package com.vendora.services;

import com.vendora.dto.response.DtoAuthResponse;
import com.vendora.entities.User;
import com.vendora.enums.AuthProvider;
import com.vendora.exception.BaseException;
import com.vendora.exception.MessageType;
import com.vendora.repositories.RefreshTokenRepository;
import com.vendora.security.JwtService;
import com.vendora.security.OAuthUserProvisioner;
import com.vendora.services.impl.AuthServiceImpl;
import com.vendora.services.impl.GoogleIdTokenService;
import com.vendora.services.impl.GoogleIdTokenService.GoogleIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceGoogleLoginTest {

    @Mock GoogleIdTokenService googleIdTokenService;
    @Mock OAuthUserProvisioner provisioner;
    @Mock JwtService jwtService;
    @Mock RefreshTokenRepository refreshTokenRepository;

    @InjectMocks AuthServiceImpl authService;

    private User user(boolean active, boolean twoFactor) {
        User u = new User();
        u.setEmail("g@test.com");
        u.setActive(active);
        u.setTwoFactorEnabled(twoFactor);
        return u;
    }

    private void identity() {
        when(googleIdTokenService.verify("tok")).thenReturn(new GoogleIdentity("g@test.com", true, "Ada", "Lovelace"));
    }

    @Test
    void invalidTokenPropagatesGoogleTokenInvalid() {
        when(googleIdTokenService.verify("bad"))
                .thenThrow(new BaseException(new com.vendora.exception.ErrorMessage(MessageType.GOOGLE_TOKEN_INVALID, null)));

        BaseException e = assertThrows(BaseException.class, () -> authService.loginWithGoogle("bad"));

        assertEquals(MessageType.GOOGLE_TOKEN_INVALID, e.getMessageType());
        verifyNoInteractions(provisioner);
    }

    @Test
    void provisionsUserWithGoogleNamesAndReturnsTokens() {
        identity();
        User u = user(true, false);
        when(provisioner.findOrCreate("g@test.com", AuthProvider.GOOGLE, "Ada", "Lovelace")).thenReturn(u);
        when(jwtService.generateRefreshTokenValue()).thenReturn("rt");
        when(jwtService.getRefreshTokenExpiry()).thenReturn(LocalDateTime.now().plusDays(1));
        when(jwtService.generateAccessToken(u)).thenReturn("at");

        DtoAuthResponse r = authService.loginWithGoogle("tok");

        assertEquals("at", r.getAccessToken());
        assertEquals("rt", r.getRefreshToken());
        assertFalse(r.isRequiresTwoFactor());
    }

    @Test
    void twoFactorUserGetsPendingTokenOnly() {
        identity();
        User u = user(true, true);
        when(provisioner.findOrCreate(any(), any(), any(), any())).thenReturn(u);
        when(jwtService.generatePending2faToken(u)).thenReturn("pending");

        DtoAuthResponse r = authService.loginWithGoogle("tok");

        assertTrue(r.isRequiresTwoFactor());
        assertEquals("pending", r.getTwoFactorPendingToken());
        assertNull(r.getAccessToken());
        assertNull(r.getRefreshToken());
        verify(jwtService, never()).generateAccessToken(any());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    void inactiveUserIsRejectedLikePasswordLogin() {
        identity();
        when(provisioner.findOrCreate(any(), any(), any(), any())).thenReturn(user(false, false));

        BaseException e = assertThrows(BaseException.class, () -> authService.loginWithGoogle("tok"));

        assertEquals(MessageType.ACCOUNT_IS_NOT_VERIFIED, e.getMessageType());
        verify(jwtService, never()).generateAccessToken(any());
    }
}
