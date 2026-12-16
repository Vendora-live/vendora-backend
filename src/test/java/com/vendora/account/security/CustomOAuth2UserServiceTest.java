package com.vendora.account.security;

import com.vendora.account.domain.User;
import com.vendora.account.domain.AuthProvider;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CustomOAuth2UserServiceTest {

    OAuthUserProvisioner provisioner = mock(OAuthUserProvisioner.class);
    CustomOAuth2UserService service = new CustomOAuth2UserService(provisioner);

    private Map<String, Object> attrs(Object emailVerified) {
        Map<String, Object> m = new HashMap<>();
        m.put("email", "a@gmail.com");
        m.put("given_name", "Ada");
        m.put("family_name", "L");
        if (emailVerified != null) m.put("email_verified", emailVerified);
        return m;
    }

    @Test
    void verifiedGoogleEmailIsProvisioned() {
        User u = new User();
        when(provisioner.findOrCreate("a@gmail.com", AuthProvider.GOOGLE, "Ada", "L")).thenReturn(u);

        assertSame(u, service.provision("google", attrs(true)));
    }

    @Test
    void unverifiedGoogleEmailIsRejected() {
        OAuth2AuthenticationException e = assertThrows(OAuth2AuthenticationException.class,
                () -> service.provision("google", attrs(false)));
        assertEquals("email_not_verified", e.getError().getErrorCode());
        verifyNoInteractions(provisioner);
    }

    @Test
    void missingEmailVerifiedClaimIsRejected() {
        assertThrows(OAuth2AuthenticationException.class, () -> service.provision("google", attrs(null)));
        verify(provisioner, never()).findOrCreate(any(), any(), any(), any());
    }

    @Test
    void stringTrueIsNotAccepted() {
        assertThrows(OAuth2AuthenticationException.class, () -> service.provision("google", attrs("true")));
    }
}
