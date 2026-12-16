package com.vendora.account.internal;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

/** Verifies Google ID tokens sent by the mobile app (audience = the Google web client id). */
@Service
@Slf4j
public class GoogleIdTokenService {

    public record GoogleIdentity(String email, boolean emailVerified, String givenName, String familyName) {}

    private final GoogleIdTokenVerifier verifier;

    @Autowired
    public GoogleIdTokenService(@Value("${spring.security.oauth2.client.registration.google.client-id}") String clientId) {
        this(new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(List.of(clientId))
                .build());
    }

    public GoogleIdTokenService(GoogleIdTokenVerifier verifier) {
        this.verifier = verifier;
    }

    public GoogleIdentity verify(String idToken) {
        GoogleIdToken token;
        try {
            token = verifier.verify(idToken);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            log.warn("[Google] ID token verification failed: {}", e.getClass().getSimpleName());
            throw invalid();
        }
        if (token == null) {
            throw invalid();
        }
        GoogleIdToken.Payload payload = token.getPayload();
        String email = payload.getEmail();
        if (email == null || email.isBlank() || !Boolean.TRUE.equals(payload.getEmailVerified())) {
            throw invalid();
        }
        return new GoogleIdentity(email, true,
                (String) payload.get("given_name"), (String) payload.get("family_name"));
    }

    private BaseException invalid() {
        return new BaseException(new ErrorMessage(MessageType.GOOGLE_TOKEN_INVALID, null));
    }
}
