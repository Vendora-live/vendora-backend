package com.vendora.account.security;

import com.vendora.cart.domain.Cart;
import com.vendora.account.domain.CustomerProfile;
import com.vendora.account.domain.User;
import com.vendora.account.domain.AuthProvider;
import com.vendora.account.domain.MembershipType;
import com.vendora.account.domain.RoleType;
import com.vendora.cart.internal.CartRepository;
import com.vendora.account.internal.CustomerProfileRepository;
import com.vendora.account.internal.UserRepository;
import com.vendora.account.internal.VerificationTokenRepository;
import com.vendora.account.domain.TokenType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Find-or-create for social sign-in (web OAuth2 and mobile Google ID token). */
@Component
@RequiredArgsConstructor
public class OAuthUserProvisioner {

    private static final int MAX_NAME_LENGTH = 50;

    private final UserRepository userRepository;
    private final CustomerProfileRepository customerProfileRepository;
    private final CartRepository cartRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationTokenRepository verificationTokenRepository;

    @Transactional
    public User findOrCreate(String email, AuthProvider provider, String givenName, String familyName) {
        return userRepository.findByEmail(email)
                .map(existing -> {
                    // backfill provider for users created before this column existed
                    if (existing.getProvider() == null) {
                        existing.setProvider(provider);
                        return userRepository.save(existing);
                    }
                    if (existing.getProvider() == AuthProvider.LOCAL && !existing.isActive()) {
                        return claimUnverifiedLocal(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> createUser(email, provider, givenName, familyName));
    }

    /**
     * The provider proved inbox ownership of an account nobody verified yet: activate it and kill whatever the
     * registrant (maybe an attacker who pre-registered the e-mail) set — password and pending verification links.
     */
    private User claimUnverifiedLocal(User existing) {
        existing.setActive(true);
        existing.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        LocalDateTime now = LocalDateTime.now();
        for (TokenType type : TokenType.values()) {
            verificationTokenRepository.invalidateAllByUserAndTokenType(existing, type, now);
        }
        return userRepository.save(existing);
    }

    private User createUser(String email, AuthProvider provider, String givenName, String familyName) {
        User user = new User();
        user.setEmail(email);
        user.setFirstName(cleanName(givenName));
        user.setLastName(cleanName(familyName));
        // Social users get a random unguessable password hash — they cannot log in via the form
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setRoleType(RoleType.INDIVIDUAL);
        user.setProvider(provider);
        user.setActive(true);
        User saved = userRepository.save(user);

        CustomerProfile profile = new CustomerProfile();
        profile.setUser(saved);
        profile.setMembershipType(MembershipType.STANDARD);
        profile.setCreatedAt(LocalDateTime.now());
        profile.setUpdatedAt(LocalDateTime.now());
        customerProfileRepository.save(profile);

        Cart cart = new Cart();
        cart.setUser(saved);
        cart.setTotalPrice(BigDecimal.ZERO);
        cartRepository.save(cart);

        return saved;
    }

    private static String cleanName(String name) {
        if (name == null) return null;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH).trim() : trimmed;
    }
}
