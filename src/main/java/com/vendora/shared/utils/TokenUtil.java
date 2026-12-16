package com.vendora.shared.utils;

import com.vendora.account.domain.User;
import org.springframework.security.core.userdetails.UserDetails;

public class TokenUtil {

    private TokenUtil() {}

    public static Long getUserIdByToken(UserDetails userDetails) {
        return ((User) userDetails).getId();
    }
}
