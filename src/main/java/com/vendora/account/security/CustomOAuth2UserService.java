package com.vendora.account.security;

import com.vendora.account.domain.User;
import com.vendora.account.domain.AuthProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final OAuthUserProvisioner provisioner;

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(request);

        return new OAuth2UserPrincipal(
                provision(request.getClientRegistration().getRegistrationId(), oAuth2User.getAttributes()),
                oAuth2User.getAttributes());
    }

    User provision(String registrationId, Map<String, Object> attributes) {
        String email = extractEmail(attributes);
        if (email == null || email.isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_found"),
                    "Email not available from " + registrationId + ". Please make your email public.");
        }

        AuthProvider provider = AuthProvider.valueOf(registrationId.toUpperCase());

        // an unverified Google e-mail proves nothing about inbox ownership: never link/activate on it
        if (provider == AuthProvider.GOOGLE && !Boolean.TRUE.equals(attributes.get("email_verified"))) {
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_verified"),
                    "Google e-mail is not verified.");
        }

        return provisioner.findOrCreate(email, provider,
                (String) attributes.get("given_name"), (String) attributes.get("family_name"));
    }

    private String extractEmail(Map<String, Object> attributes) {
        return (String) attributes.get("email");
    }
}
