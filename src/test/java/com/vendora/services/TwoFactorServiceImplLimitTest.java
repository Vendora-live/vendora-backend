package com.vendora.services;

import com.vendora.dto.request.DtoTwoFactorDisableRequest;
import com.vendora.dto.request.DtoTwoFactorEnableRequest;
import com.vendora.entities.User;
import com.vendora.exception.BaseException;
import com.vendora.exception.MessageType;
import com.vendora.repositories.UserRepository;
import com.vendora.services.impl.RecoveryCodeService;
import com.vendora.services.impl.TwoFactorAttemptLimiter;
import com.vendora.services.impl.TwoFactorServiceImpl;
import dev.samstevens.totp.code.CodeVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TwoFactorServiceImplLimitTest {

    UserRepository userRepository = mock(UserRepository.class);
    CodeVerifier codeVerifier = mock(CodeVerifier.class);
    RecoveryCodeService recoveryCodes = mock(RecoveryCodeService.class);
    TwoFactorAttemptLimiter limiter = mock(TwoFactorAttemptLimiter.class);
    TwoFactorServiceImpl service = new TwoFactorServiceImpl(userRepository, null, null, codeVerifier, recoveryCodes, limiter);
    User user = new User();

    @BeforeEach
    void setUp() {
        user.setEmail("a@b.com");
        user.setTwoFactorEnabled(true);
        user.setTotpSecret("SECRET");
        when(userRepository.findByEmail("a@b.com")).thenReturn(Optional.of(user));
    }

    @Test
    void wrong_code_records_a_failure() {
        when(codeVerifier.isValidCode("SECRET", "123456")).thenReturn(false);
        assertFalse(service.verifyCodeOrRecovery(user, "123456"));
        verify(limiter).recordFailure("a@b.com");
        verify(limiter, never()).reset(any());
    }

    @Test
    void right_code_resets_the_counter() {
        when(codeVerifier.isValidCode("SECRET", "123456")).thenReturn(true);
        assertTrue(service.verifyCodeOrRecovery(user, "123456"));
        verify(limiter).reset("a@b.com");
        verify(limiter, never()).recordFailure(any());
    }

    @Test
    void locked_account_is_rejected_before_the_code_is_checked() {
        doThrow(new BaseException(new com.vendora.exception.ErrorMessage(MessageType.TOO_MANY_ATTEMPTS, null)))
                .when(limiter).assertNotLocked("a@b.com");
        assertThrows(BaseException.class, () -> service.verifyCodeOrRecovery(user, "123456"));
        verifyNoInteractions(codeVerifier);
    }

    @Test
    void recovery_code_failure_counts_too() {
        when(recoveryCodes.consume(user, "abcd-efgh")).thenReturn(false);
        assertFalse(service.verifyCodeOrRecovery(user, "abcd-efgh"));
        verify(limiter).recordFailure("a@b.com");
    }

    @Test
    void regenerate_recovery_codes_counts_failures_and_respects_the_lock() {
        when(codeVerifier.isValidCode("SECRET", "000000")).thenReturn(false);
        DtoTwoFactorEnableRequest req = new DtoTwoFactorEnableRequest();
        req.setCode("000000");
        assertThrows(BaseException.class, () -> service.regenerateRecoveryCodes("a@b.com", req));
        verify(limiter).assertNotLocked("a@b.com");
        verify(limiter).recordFailure("a@b.com");
    }

    @Test
    void disable_with_wrong_code_is_counted() {
        when(codeVerifier.isValidCode("SECRET", "000000")).thenReturn(false);
        DtoTwoFactorDisableRequest req = new DtoTwoFactorDisableRequest();
        req.setCode("000000");
        assertThrows(BaseException.class, () -> service.disable("a@b.com", req));
        verify(limiter).recordFailure("a@b.com");
    }
}
