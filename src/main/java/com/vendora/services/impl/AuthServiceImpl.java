package com.vendora.services.impl;

import com.vendora.dto.request.DtoForgotPasswordRequest;
import com.vendora.dto.request.DtoLoginRequest;
import com.vendora.dto.request.DtoRegisterRequest;
import com.vendora.dto.request.DtoResendVerificationRequest;
import com.vendora.dto.request.DtoResetPasswordRequest;
import com.vendora.dto.request.DtoVerifyTotpRequest;
import com.vendora.dto.response.DtoAuthResponse;
import com.vendora.entities.*;
import com.vendora.enums.AuthProvider;
import com.vendora.enums.MembershipType;
import com.vendora.enums.RoleType;
import com.vendora.enums.TokenType;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.CartRepository;
import com.vendora.repositories.CustomerProfileRepository;
import com.vendora.repositories.RefreshTokenRepository;
import com.vendora.repositories.UserRepository;
import com.vendora.security.JwtService;
import com.vendora.security.OAuthUserProvisioner;
import com.vendora.services.IAuthService;
import com.vendora.services.IEmailService;
import com.vendora.services.ITwoFactorService;
import com.vendora.services.IVerificationTokenService;
import io.jsonwebtoken.JwtException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class AuthServiceImpl implements IAuthService {

    private static final Duration REUSE_GRACE = Duration.ofSeconds(30);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final IVerificationTokenService verificationTokenService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final IEmailService emailService;
    private final CartRepository cartRepository;
    private final CustomerProfileRepository customerProfileRepository;
    private final ITwoFactorService twoFactorService;
    private final GoogleIdTokenService googleIdTokenService;
    private final OAuthUserProvisioner oAuthUserProvisioner;

    @Override
    public DtoAuthResponse login(DtoLoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));
        } catch (DisabledException e) {
            throw new BaseException(new ErrorMessage(MessageType.ACCOUNT_IS_NOT_VERIFIED, null));
        } catch (BadCredentialsException e) {
            throw new BaseException(new ErrorMessage(MessageType.INVALID_EMAIL_OR_PASSWORD, null));
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, request.getEmail())));

        if (user.isTwoFactorEnabled()) {
            String pendingToken = jwtService.generatePending2faToken(user);
            return DtoAuthResponse.pending2fa(pendingToken);
        }

        return buildFullAuthResponse(user);
    }

    @Override
    public DtoAuthResponse loginWithGoogle(String idToken) {
        GoogleIdTokenService.GoogleIdentity identity = googleIdTokenService.verify(idToken);
        User user = oAuthUserProvisioner.findOrCreate(identity.email(), AuthProvider.GOOGLE,
                identity.givenName(), identity.familyName());

        // same gate as password login (DisabledException -> ACCOUNT_IS_NOT_VERIFIED)
        if (!user.isEnabled()) {
            throw new BaseException(new ErrorMessage(MessageType.ACCOUNT_IS_NOT_VERIFIED, null));
        }

        if (user.isTwoFactorEnabled()) {
            return DtoAuthResponse.pending2fa(jwtService.generatePending2faToken(user));
        }
        return buildFullAuthResponse(user);
    }

    @Override
    public void register(DtoRegisterRequest request) {
        User existing = userRepository.findByEmail(request.getEmail()).orElse(null);
        if (existing != null) {
            // Unverified LOCAL account: never touch password/fields (pre-account hijacking), only resend the mail.
            if (isUnverifiedLocal(existing)) {
                sendNewVerificationEmail(existing);
                return;
            }
            throw new BaseException(new ErrorMessage(MessageType.EMAIL_ALREADY_EXISTS, request.getEmail()));
        }

        User user = new User();
        user.setEmail(request.getEmail());
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRoleType(RoleType.INDIVIDUAL); // default
        user.setProvider(AuthProvider.LOCAL);
        user.setActive(false);
        User savedUser = userRepository.save(user);

        CustomerProfile initializedProfile = new CustomerProfile();
        initializedProfile.setUser(savedUser);
        initializedProfile.setMembershipType(MembershipType.STANDARD);
        initializedProfile.setCreatedAt(LocalDateTime.now());
        initializedProfile.setUpdatedAt(LocalDateTime.now());
        if (request.getAge() > 0 && request.getAge() < 150) {
            initializedProfile.setAge(request.getAge());
        }
        if (request.getCity() != null && !request.getCity().isEmpty()) {
            initializedProfile.setCity(request.getCity());
        }
        if (request.getState() != null && !request.getState().isEmpty()) {
            initializedProfile.setState(request.getState());
        }
        if (request.getCountry() != null && !request.getCountry().isEmpty()) {
            initializedProfile.setCountry(request.getCountry());
        }
        customerProfileRepository.save(initializedProfile);

        Cart cart = new Cart();
        cart.setUser(savedUser);
        cart.setTotalPrice(BigDecimal.ZERO);
        cartRepository.save(cart);


        sendNewVerificationEmail(user);
    }

    @Override
    public void resendVerification(DtoResendVerificationRequest request) {
        userRepository.findByEmail(request.getEmail())
                .filter(this::isUnverifiedLocal)
                .ifPresent(this::sendNewVerificationEmail);
    }

    private boolean isUnverifiedLocal(User user) {
        return !user.isActive() && user.getProvider() == AuthProvider.LOCAL;
    }

    private void sendNewVerificationEmail(User user) {
        VerificationToken verificationToken = verificationTokenService
                .createToken(user, TokenType.EMAIL_VERIFICATION, 24 * 60);
        emailService.sendVerificationEmail(user.getEmail(), verificationToken.getToken(), user.getPreferredLanguage());
    }

    /** No rollback on BaseException: the reuse branch revokes every session and then throws. */
    @Override
    @Transactional(dontRollbackOn = BaseException.class)
    public DtoAuthResponse refresh(String refreshTokenValue) {
        RefreshToken stored = refreshTokenRepository
                .findByToken(refreshTokenValue)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.REFRESH_TOKEN_NOT_FOUND, null)));

        if (stored.isRevoked()) {
            if (stored.getReplacedBy() != null && !rotatedJustNow(stored)) {
                // Bu token daha önce rotation'da kullanılmış — eski token tekrar sunuluyor.
                // Token çalınmış olabilir, kullanıcının tüm sessionlarını kapat.
                log.warn("[Security] Refresh token reuse detected for user: {}", stored.getUser().getEmail());
                refreshTokenRepository.revokeAllByUser(stored.getUser(), LocalDateTime.now());
                throw new BaseException(new ErrorMessage(MessageType.REFRESH_TOKEN_REUSE_DETECTED, null));
            }
            throw new BaseException(new ErrorMessage(MessageType.REFRESH_TOKEN_IS_EXPIRED, null));
        }

        if (stored.isExpired()) {
            throw new BaseException(new ErrorMessage(MessageType.REFRESH_TOKEN_IS_EXPIRED, null));
        }

        RefreshToken newRefreshToken = new RefreshToken();
        newRefreshToken.setToken(jwtService.generateRefreshTokenValue());
        newRefreshToken.setUser(stored.getUser());
        newRefreshToken.setExpiresAt(jwtService.getRefreshTokenExpiry());
        refreshTokenRepository.save(newRefreshToken);

        stored.setRevokedAt(LocalDateTime.now());
        stored.setReplacedBy(newRefreshToken);
        refreshTokenRepository.save(stored);

        User refreshedUser = stored.getUser();
        String newAccessToken = jwtService.generateAccessToken(refreshedUser);
        Long storeId = refreshedUser.getRoleType() == RoleType.CORPORATE && refreshedUser.getStore() != null
                ? refreshedUser.getStore().getId() : null;
        return new DtoAuthResponse(newAccessToken, newRefreshToken.getToken(), refreshedUser.getRoleType(),
                refreshedUser.getId(), storeId, refreshedUser.getEmail(),
                refreshedUser.getPreferredTheme(), refreshedUser.getPreferredLanguage());
    }

    /** Two tabs, or a retry after a lost response, may present the same token seconds apart: not theft. */
    private static boolean rotatedJustNow(RefreshToken token) {
        return token.getRevokedAt().isAfter(LocalDateTime.now().minus(REUSE_GRACE));
    }

    @Override
    public void logout(String refreshTokenValue) {
        refreshTokenRepository.findByToken(refreshTokenValue)
                .ifPresent(t -> {
                    t.setRevokedAt(LocalDateTime.now());
                    refreshTokenRepository.save(t);
                });
    }

    @Override
    public void verifyEmail(String token) {
        VerificationToken verificationToken = verificationTokenService
                .validateToken(token, TokenType.EMAIL_VERIFICATION);

        User user = verificationToken.getUser();
        user.setActive(true);
        userRepository.save(user);
        emailService.sendWelcomeEmail(user.getEmail(), user.getPreferredLanguage());

        verificationTokenService.markAsUsed(verificationToken);
    }

    @Override
    public void forgotPassword(DtoForgotPasswordRequest request) {
        userRepository.findByEmail(request.getEmail())
                .ifPresent(user -> {
                    VerificationToken resetToken = verificationTokenService
                            .createToken(user, TokenType.PASSWORD_RESET, 15);
                    emailService.sendPasswordResetEmail(user.getEmail(), resetToken.getToken(), user.getPreferredLanguage());
                });
    }

    @Override
    public void resetPassword(DtoResetPasswordRequest request) {
        VerificationToken verificationToken = verificationTokenService
                .validateToken(request.getToken(), TokenType.PASSWORD_RESET);

        User user = verificationToken.getUser();

        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BaseException(new ErrorMessage(MessageType.SAME_PASSWORD, null));
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        if (isUnverifiedLocal(user)) {
            user.setActive(true); // the reset link proves inbox ownership
        }
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUser(user, LocalDateTime.now());

        verificationTokenService.markAsUsed(verificationToken);
    }

    @Override
    public DtoAuthResponse verifyTotp(DtoVerifyTotpRequest request) {
        String email;
        if (request.getPendingToken() == null || request.getPendingToken().isBlank()) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_PENDING_TOKEN_INVALID, null));
        }
        try {
            if (jwtService.isPendingTwoFactorToken(request.getPendingToken())) {
                email = jwtService.extractUsername(request.getPendingToken());
            } else {
                throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_PENDING_TOKEN_INVALID, null));
            }
        } catch (JwtException e) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_PENDING_TOKEN_INVALID, null));
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND_BY_EMAIL, email)));

        if (!user.isTwoFactorEnabled() || user.getTotpSecret() == null) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_NOT_ENABLED, null));
        }

        if (!twoFactorService.verifyCodeOrRecovery(user, request.getCode())) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_INVALID_CODE, null));
        }

        return buildFullAuthResponse(user);
    }

    private DtoAuthResponse buildFullAuthResponse(User user) {
        refreshTokenRepository.revokeAllByUser(user, LocalDateTime.now());

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(jwtService.generateRefreshTokenValue());
        refreshToken.setUser(user);
        refreshToken.setExpiresAt(jwtService.getRefreshTokenExpiry());
        refreshTokenRepository.save(refreshToken);

        String accessToken = jwtService.generateAccessToken(user);
        Long storeId = user.getRoleType() == RoleType.CORPORATE && user.getStore() != null
                ? user.getStore().getId() : null;

        return new DtoAuthResponse(accessToken, refreshToken.getToken(), user.getRoleType(),
                user.getId(), storeId, user.getEmail(),
                user.getPreferredTheme(), user.getPreferredLanguage());
    }
}
