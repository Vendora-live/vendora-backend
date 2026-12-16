package com.vendora.shared.utils;

import com.vendora.shared.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TokenUtilTest {

    private record Principal(Long id) implements UserDetails, AuthenticatedUser {
        @Override
        public Long getId() {
            return id;
        }

        @Override
        public Collection<? extends GrantedAuthority> getAuthorities() {
            return List.of();
        }

        @Override
        public String getPassword() {
            return null;
        }

        @Override
        public String getUsername() {
            return "p";
        }
    }

    @Test
    void reads_the_id_from_any_authenticated_user_not_only_the_account_entity() {
        assertEquals(7L, TokenUtil.getUserIdByToken(new Principal(7L)));
    }
}
