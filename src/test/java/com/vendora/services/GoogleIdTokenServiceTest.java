package com.vendora.services;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.vendora.exception.BaseException;
import com.vendora.exception.MessageType;
import com.vendora.services.impl.GoogleIdTokenService;
import com.vendora.services.impl.GoogleIdTokenService.GoogleIdentity;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.security.GeneralSecurityException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoogleIdTokenServiceTest {

    private final GoogleIdTokenVerifier verifier = mock(GoogleIdTokenVerifier.class);
    private final GoogleIdTokenService service = new GoogleIdTokenService(verifier);

    private GoogleIdToken token(String email, Boolean verified, String given, String family) {
        GoogleIdToken.Payload p = new GoogleIdToken.Payload();
        p.setEmail(email);
        p.setEmailVerified(verified);
        p.set("given_name", given);
        p.set("family_name", family);
        GoogleIdToken t = mock(GoogleIdToken.class);
        when(t.getPayload()).thenReturn(p);
        return t;
    }

    private void assertInvalid(String idToken) {
        BaseException e = assertThrows(BaseException.class, () -> service.verify(idToken));
        assertEquals(MessageType.GOOGLE_TOKEN_INVALID, e.getMessageType());
    }

    @Test
    void verifierReturningNullIsInvalid() throws Exception {
        when(verifier.verify("t")).thenReturn(null);
        assertInvalid("t");
    }

    @Test
    void verifierErrorsAreInvalid() throws Exception {
        when(verifier.verify("t")).thenThrow(new GeneralSecurityException("boom"));
        assertInvalid("t");
        when(verifier.verify("io")).thenThrow(new IOException("boom"));
        assertInvalid("io");
    }

    @Test
    void unverifiedEmailIsInvalid() throws Exception {
        GoogleIdToken t = token("a@b.com", false, "A", "B");
        when(verifier.verify("t")).thenReturn(t);
        assertInvalid("t");
    }

    @Test
    void missingEmailIsInvalid() throws Exception {
        GoogleIdToken t = token(null, true, "A", "B");
        when(verifier.verify("t")).thenReturn(t);
        assertInvalid("t");
    }

    @Test
    void validTokenReturnsIdentity() throws Exception {
        GoogleIdToken t = token("a@b.com", true, "Ada", "Lovelace");
        when(verifier.verify("t")).thenReturn(t);

        GoogleIdentity id = service.verify("t");

        assertEquals(new GoogleIdentity("a@b.com", true, "Ada", "Lovelace"), id);
    }
}
