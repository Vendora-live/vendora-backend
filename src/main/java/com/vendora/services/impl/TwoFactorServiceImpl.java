package com.vendora.services.impl;

import com.vendora.dto.request.DtoTwoFactorDisableRequest;
import com.vendora.dto.request.DtoTwoFactorEnableRequest;
import com.vendora.dto.response.DtoRecoveryCodesResponse;
import com.vendora.dto.response.DtoTwoFactorSetupResponse;
import com.vendora.dto.response.DtoTwoFactorStatusResponse;
import com.vendora.entities.User;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.UserRepository;
import com.vendora.services.ITwoFactorService;
import dev.samstevens.totp.code.CodeVerifier;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.QrGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.util.Utils;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Transactional
public class TwoFactorServiceImpl implements ITwoFactorService {

    private final UserRepository userRepository;
    private final SecretGenerator secretGenerator;
    private final QrGenerator qrGenerator;
    private final CodeVerifier codeVerifier;
    private final RecoveryCodeService recoveryCodeService;
    private final TwoFactorAttemptLimiter attemptLimiter;

    @Override
    public DtoTwoFactorSetupResponse setup(String userEmail) {
        User user = findUser(userEmail);
        if (user.isTwoFactorEnabled()) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_ALREADY_ENABLED, null));
        }

        String secret = secretGenerator.generate();
        user.setTotpSecret(secret);
        userRepository.save(user);

        QrData qrData = new QrData.Builder()
                .label(userEmail)
                .secret(secret)
                .issuer("Vendora")
                .build();

        try {
            String qrImageUrl = Utils.getDataUriForImage(
                    qrGenerator.generate(qrData),
                    qrGenerator.getImageMimeType()
            );
            return new DtoTwoFactorSetupResponse(qrImageUrl, secret);
        } catch (QrGenerationException e) {
            throw new BaseException(new ErrorMessage(MessageType.GENERAL_EXCEPTION, null));
        }
    }

    @Override
    public DtoRecoveryCodesResponse enable(String userEmail, DtoTwoFactorEnableRequest request) {
        User user = findUser(userEmail);
        if (user.isTwoFactorEnabled()) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_ALREADY_ENABLED, null));
        }
        if (user.getTotpSecret() == null) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_NOT_SETUP, null));
        }
        if (!codeVerifier.isValidCode(user.getTotpSecret(), request.getCode())) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_INVALID_CODE, null));
        }
        user.setTwoFactorEnabled(true);
        userRepository.save(user);
        return new DtoRecoveryCodesResponse(recoveryCodeService.regenerate(user));
    }

    @Override
    public DtoRecoveryCodesResponse regenerateRecoveryCodes(String userEmail, DtoTwoFactorEnableRequest request) {
        User user = findUser(userEmail);
        if (!user.isTwoFactorEnabled() || user.getTotpSecret() == null) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_NOT_ENABLED, null));
        }
        attemptLimiter.assertNotLocked(user.getEmail());
        if (!codeVerifier.isValidCode(user.getTotpSecret(), request.getCode())) {
            attemptLimiter.recordFailure(user.getEmail());
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_INVALID_CODE, null));
        }
        attemptLimiter.reset(user.getEmail());
        return new DtoRecoveryCodesResponse(recoveryCodeService.regenerate(user));
    }

    @Override
    public void disable(String userEmail, DtoTwoFactorDisableRequest request) {
        User user = findUser(userEmail);
        if (!user.isTwoFactorEnabled()) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_NOT_ENABLED, null));
        }
        if (!verifyCodeOrRecovery(user, request.getCode())) {
            throw new BaseException(new ErrorMessage(MessageType.TWO_FACTOR_INVALID_CODE, null));
        }
        user.setTwoFactorEnabled(false);
        user.setTotpSecret(null);
        userRepository.save(user);
        recoveryCodeService.deleteAll(user);
    }

    @Override
    public DtoTwoFactorStatusResponse getStatus(String userEmail) {
        User user = findUser(userEmail);
        return new DtoTwoFactorStatusResponse(user.isTwoFactorEnabled(), recoveryCodeService.remaining(user));
    }

    @Override
    public boolean verifyCode(String secret, String code) {
        return codeVerifier.isValidCode(secret, code);
    }

    @Override
    public boolean verifyCodeOrRecovery(User user, String code) {
        attemptLimiter.assertNotLocked(user.getEmail());
        boolean valid = checkCodeOrRecovery(user, code);
        if (valid) {
            attemptLimiter.reset(user.getEmail());
        } else {
            attemptLimiter.recordFailure(user.getEmail());
        }
        return valid;
    }

    private boolean checkCodeOrRecovery(User user, String code) {
        if (code == null) {
            return false;
        }
        String trimmed = code.trim();
        if (trimmed.matches("\\d{6}")) {
            return user.getTotpSecret() != null && codeVerifier.isValidCode(user.getTotpSecret(), trimmed);
        }
        return recoveryCodeService.consume(user, trimmed);
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND_BY_EMAIL, email)));
    }
}
