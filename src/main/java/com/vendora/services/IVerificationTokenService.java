package com.vendora.services;

import com.vendora.entities.User;
import com.vendora.entities.VerificationToken;
import com.vendora.enums.TokenType;

public interface IVerificationTokenService {

    VerificationToken createToken(User user, TokenType tokenType, int expiryMinutes);

    VerificationToken validateToken(String token, TokenType tokenType);

    void markAsUsed(VerificationToken token);
}
