package com.vendora.account.internal;

import com.vendora.account.dto.DtoRegisterRequest;
import com.vendora.account.dto.DtoResendVerificationRequest;
import com.vendora.account.dto.DtoResetPasswordRequest;
import com.vendora.account.domain.User;
import com.vendora.account.domain.VerificationToken;
import com.vendora.account.domain.AuthProvider;
import com.vendora.account.domain.TokenType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.UserRegistered;
import com.vendora.account.IVerificationTokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock IVerificationTokenService verificationTokenService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AccountMailer accountMailer;
    @Mock ApplicationEventPublisher eventPublisher;
    @Mock CustomerProfileRepository customerProfileRepository;

    @InjectMocks AuthServiceImpl authService;

    private static final String EMAIL = "a@test.com";

    private User user(boolean active, AuthProvider provider) {
        User u = new User();
        u.setEmail(EMAIL);
        u.setPasswordHash("ORIGINAL_HASH");
        u.setProvider(provider);
        u.setActive(active);
        u.setPreferredLanguage("en");
        return u;
    }

    private VerificationToken token(User u, String value) {
        VerificationToken t = new VerificationToken();
        t.setToken(value);
        t.setUser(u);
        return t;
    }

    private DtoRegisterRequest registerRequest() {
        return new DtoRegisterRequest(EMAIL, "Ali", "Veli", "attackerPass1", 0, null, null, null);
    }

    // ── re-register (D5) ──────────────────────────────────────────────────────

    @Test
    void register_on_inactive_local_account_only_resends_verification_and_changes_nothing() {
        User existing = user(false, AuthProvider.LOCAL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(existing));
        when(verificationTokenService.createToken(existing, TokenType.EMAIL_VERIFICATION, 24 * 60))
                .thenReturn(token(existing, "tok-1"));

        authService.register(registerRequest());

        assertEquals("ORIGINAL_HASH", existing.getPasswordHash());
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any());
        verify(customerProfileRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
        verify(accountMailer).sendVerificationEmail(EMAIL, "tok-1", "en");
    }

    @Test
    void register_stores_trimmed_first_and_last_name() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("HASH");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(verificationTokenService.createToken(any(), eq(TokenType.EMAIL_VERIFICATION), anyInt()))
                .thenReturn(token(user(false, AuthProvider.LOCAL), "tok-2"));
        DtoRegisterRequest request = new DtoRegisterRequest(EMAIL, "  Furkan ", " Demirci  ", "pass1234", 0, null, null, null);

        authService.register(request);

        org.mockito.ArgumentCaptor<User> saved = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertEquals("Furkan", saved.getValue().getFirstName());
        assertEquals("Demirci", saved.getValue().getLastName());
    }

    @Test
    void register_on_active_account_still_fails_with_email_already_exists() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(true, AuthProvider.LOCAL)));

        BaseException ex = assertThrows(BaseException.class, () -> authService.register(registerRequest()));

        assertTrue(ex.getMessage().startsWith(MessageType.EMAIL_ALREADY_EXISTS.getMessage()));
        verify(userRepository, never()).save(any());
        verify(accountMailer, never()).sendVerificationEmail(any(), any(), any());
    }

    @Test
    void register_on_inactive_non_local_account_still_fails_with_email_already_exists() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(false, AuthProvider.GOOGLE)));

        BaseException ex = assertThrows(BaseException.class, () -> authService.register(registerRequest()));

        assertTrue(ex.getMessage().startsWith(MessageType.EMAIL_ALREADY_EXISTS.getMessage()));
        verify(accountMailer, never()).sendVerificationEmail(any(), any(), any());
    }

    @Test
    void register_of_a_new_account_announces_the_new_user_after_it_is_saved() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hash");
        when(userRepository.save(any(User.class))).thenAnswer(i -> {
            User saved = i.getArgument(0);
            saved.setId(9L);
            return saved;
        });
        when(verificationTokenService.createToken(any(User.class), eq(TokenType.EMAIL_VERIFICATION), anyInt()))
                .thenReturn(token(new User(), "tok-9"));

        authService.register(registerRequest());

        verify(eventPublisher).publishEvent(new UserRegistered(9L));
    }

    // ── reset password activates ──────────────────────────────────────────────

    private DtoResetPasswordRequest resetRequest() {
        DtoResetPasswordRequest r = new DtoResetPasswordRequest();
        r.setToken("reset-tok");
        r.setNewPassword("brandNew1");
        return r;
    }

    @Test
    void resetPassword_on_inactive_local_account_activates_and_sets_new_hash() {
        User u = user(false, AuthProvider.LOCAL);
        VerificationToken t = token(u, "reset-tok");
        when(verificationTokenService.validateToken("reset-tok", TokenType.PASSWORD_RESET)).thenReturn(t);
        when(passwordEncoder.matches("brandNew1", "ORIGINAL_HASH")).thenReturn(false);
        when(passwordEncoder.encode("brandNew1")).thenReturn("NEW_HASH");

        authService.resetPassword(resetRequest());

        assertTrue(u.isActive());
        assertEquals("NEW_HASH", u.getPasswordHash());
        verify(userRepository).save(u);
    }

    @Test
    void resetPassword_on_active_account_stays_active() {
        User u = user(true, AuthProvider.LOCAL);
        when(verificationTokenService.validateToken("reset-tok", TokenType.PASSWORD_RESET))
                .thenReturn(token(u, "reset-tok"));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);
        when(passwordEncoder.encode("brandNew1")).thenReturn("NEW_HASH");

        authService.resetPassword(resetRequest());

        assertTrue(u.isActive());
        assertEquals("NEW_HASH", u.getPasswordHash());
    }

    // ── resend verification ───────────────────────────────────────────────────

    private DtoResendVerificationRequest resendRequest() {
        DtoResendVerificationRequest r = new DtoResendVerificationRequest();
        r.setEmail(EMAIL);
        return r;
    }

    @Test
    void resendVerification_for_unknown_email_sends_nothing_and_does_not_throw() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> authService.resendVerification(resendRequest()));

        verify(verificationTokenService, never()).createToken(any(), any(), anyInt());
        verify(accountMailer, never()).sendVerificationEmail(any(), any(), any());
    }

    @Test
    void resendVerification_for_active_account_sends_nothing() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(true, AuthProvider.LOCAL)));

        assertDoesNotThrow(() -> authService.resendVerification(resendRequest()));

        verify(accountMailer, never()).sendVerificationEmail(any(), any(), any());
    }

    @Test
    void resendVerification_for_inactive_non_local_account_sends_nothing() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(false, AuthProvider.GITHUB)));

        assertDoesNotThrow(() -> authService.resendVerification(resendRequest()));

        verify(accountMailer, never()).sendVerificationEmail(any(), any(), any());
    }

    @Test
    void resendVerification_for_inactive_local_account_sends_fresh_verification_mail() {
        User u = user(false, AuthProvider.LOCAL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(u));
        when(verificationTokenService.createToken(eq(u), eq(TokenType.EMAIL_VERIFICATION), eq(24 * 60)))
                .thenReturn(token(u, "tok-2"));

        authService.resendVerification(resendRequest());

        verify(accountMailer).sendVerificationEmail(EMAIL, "tok-2", "en");
    }
}
