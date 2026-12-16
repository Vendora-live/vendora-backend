package com.vendora.account.security;

import com.vendora.account.domain.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final AuthCookieWriter cookieWriter;

    @Value("${app.mail.base-url:http://localhost:4200}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2UserPrincipal principal = (OAuth2UserPrincipal) authentication.getPrincipal();
        User user = principal.getUser();

        if (user.isTwoFactorEnabled()) {
            cookieWriter.writePending2fa(response, user);
            response.sendRedirect(frontendUrl + "/oauth2/callback?twoFactor=required");
            return;
        }

        cookieWriter.writeLogin(response, user);

        response.sendRedirect(frontendUrl + "/oauth2/callback?loginSuccess=true&role=" + user.getRoleType().name());
    }
}
