package com.vendora.account.internal;

import com.vendora.account.domain.User;
import com.vendora.account.domain.VerificationToken;
import com.vendora.account.domain.TokenType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IVerificationTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VerificationTokenServiceImpl implements IVerificationTokenService {

    private final VerificationTokenRepository verificationTokenRepository;

    @Override
    public VerificationToken createToken(User user, TokenType tokenType, int expiryMinutes) {
        verificationTokenRepository.invalidateAllByUserAndTokenType(
                user, tokenType, LocalDateTime.now()
        );

        VerificationToken token = VerificationToken.builder()
                .token(UUID.randomUUID().toString())
                .user(user)
                .tokenType(tokenType)
                .expiresAt(LocalDateTime.now().plusMinutes(expiryMinutes))
                .build();

        return verificationTokenRepository.save(token);
    }

    @Override
    public VerificationToken validateToken(String token, TokenType tokenType) {
        VerificationToken verificationToken = verificationTokenRepository.findByTokenAndTokenType(token, tokenType)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.INVALID_VERIFICATION_TOKEN, token)));

        if (!verificationToken.isValid()) {
            if (verificationToken.isExpired()) {
                throw new BaseException(new ErrorMessage(MessageType.TOKEN_HAS_EXPIRED, token));
            }
            throw new BaseException(new ErrorMessage(MessageType.TOKEN_HAS_ALREADY_BEEN_USED, token));
        }

        return verificationToken;
    }

    @Override
    public void markAsUsed(VerificationToken token) {
        token.setUsedAt(LocalDateTime.now());
        verificationTokenRepository.save(token);
    }
}
