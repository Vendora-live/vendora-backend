package com.vendora.shared.utils;

import com.vendora.shared.AuthenticatedUser;
import org.springframework.security.core.userdetails.UserDetails;

public class TokenUtil {

    private TokenUtil() {}

    public static Long getUserIdByToken(UserDetails userDetails) {
        return ((AuthenticatedUser) userDetails).getId();
    }
}
