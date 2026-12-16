package com.vendora.account;

import com.vendora.account.domain.User;
import com.vendora.account.domain.VerificationToken;
import com.vendora.account.domain.TokenType;

public interface IVerificationTokenService {

    VerificationToken createToken(User user, TokenType tokenType, int expiryMinutes);

    VerificationToken validateToken(String token, TokenType tokenType);

    void markAsUsed(VerificationToken token);
}
