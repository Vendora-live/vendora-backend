package com.vendora.account.security;

import com.vendora.cart.domain.Cart;
import com.vendora.account.domain.CustomerProfile;
import com.vendora.account.domain.User;
import com.vendora.account.domain.AuthProvider;
import com.vendora.account.domain.RoleType;
import com.vendora.cart.internal.CartRepository;
import com.vendora.account.internal.CustomerProfileRepository;
import com.vendora.account.internal.UserRepository;
import com.vendora.account.internal.VerificationTokenRepository;
import com.vendora.account.domain.TokenType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OAuthUserProvisionerTest {

    @Mock UserRepository userRepository;
    @Mock CustomerProfileRepository customerProfileRepository;
    @Mock CartRepository cartRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock VerificationTokenRepository verificationTokenRepository;

    OAuthUserProvisioner provisioner;

    @BeforeEach
    void setUp() {
        provisioner = new OAuthUserProvisioner(userRepository, customerProfileRepository, cartRepository, passwordEncoder,
                verificationTokenRepository);
    }

    private void stubNewUser() {
        when(userRepository.findByEmail("new@x.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hash");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void newUserGetsNamesProfileAndCart() {
        stubNewUser();

        User u = provisioner.findOrCreate("new@x.com", AuthProvider.GOOGLE, "  Ada ", "Lovelace");

        assertEquals("Ada", u.getFirstName());
        assertEquals("Lovelace", u.getLastName());
        assertEquals(RoleType.INDIVIDUAL, u.getRoleType());
        assertEquals(AuthProvider.GOOGLE, u.getProvider());
        assertTrue(u.isActive());
        assertEquals("hash", u.getPasswordHash());
        ArgumentCaptor<CustomerProfile> p = ArgumentCaptor.forClass(CustomerProfile.class);
        verify(customerProfileRepository).save(p.capture());
        assertSame(u, p.getValue().getUser());
        ArgumentCaptor<Cart> c = ArgumentCaptor.forClass(Cart.class);
        verify(cartRepository).save(c.capture());
        assertSame(u, c.getValue().getUser());
    }

    @Test
    void existingUserNamesStayUntouched() {
        User existing = new User();
        existing.setEmail("old@x.com");
        existing.setFirstName("Keep");
        existing.setLastName("Me");
        existing.setProvider(AuthProvider.LOCAL);
        when(userRepository.findByEmail("old@x.com")).thenReturn(Optional.of(existing));

        User u = provisioner.findOrCreate("old@x.com", AuthProvider.GOOGLE, "Other", "Name");

        assertSame(existing, u);
        assertEquals("Keep", u.getFirstName());
        assertEquals("Me", u.getLastName());
        assertEquals(AuthProvider.LOCAL, u.getProvider());
        verify(customerProfileRepository, never()).save(any());
        verify(cartRepository, never()).save(any());
    }

    @Test
    void existingUserWithoutProviderGetsProviderBackfilled() {
        User existing = new User();
        existing.setEmail("old@x.com");
        existing.setProvider(null);
        when(userRepository.findByEmail("old@x.com")).thenReturn(Optional.of(existing));
        when(userRepository.save(existing)).thenReturn(existing);

        User u = provisioner.findOrCreate("old@x.com", AuthProvider.GOOGLE, "A", "B");

        assertEquals(AuthProvider.GOOGLE, u.getProvider());
        assertNull(u.getFirstName());
    }

    @Test
    void longNamesAreCutTo50() {
        stubNewUser();

        User u = provisioner.findOrCreate("new@x.com", AuthProvider.GOOGLE, "a".repeat(80), "b".repeat(51));

        assertEquals(50, u.getFirstName().length());
        assertEquals(50, u.getLastName().length());
    }

    @Test
    void blankOrNullNamesBecomeNull() {
        stubNewUser();

        User u = provisioner.findOrCreate("new@x.com", AuthProvider.GOOGLE, "   ", null);

        assertNull(u.getFirstName());
        assertNull(u.getLastName());
    }

    @Test
    void unverifiedLocalAccountIsActivatedWithRandomPasswordAndTokensInvalidated() {
        User existing = new User();
        existing.setEmail("victim@x.com");
        existing.setProvider(AuthProvider.LOCAL);
        existing.setActive(false);
        existing.setPasswordHash("attacker-hash");
        when(userRepository.findByEmail("victim@x.com")).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode(anyString())).thenReturn("random-hash");
        when(userRepository.save(existing)).thenReturn(existing);

        User u = provisioner.findOrCreate("victim@x.com", AuthProvider.GOOGLE, "A", "B");

        assertTrue(u.isActive());
        assertEquals("random-hash", u.getPasswordHash());
        assertEquals(AuthProvider.LOCAL, u.getProvider());
        for (TokenType type : TokenType.values()) {
            verify(verificationTokenRepository).invalidateAllByUserAndTokenType(eq(existing), eq(type), any());
        }
    }

    @Test
    void verifiedLocalAccountKeepsItsPassword() {
        User existing = new User();
        existing.setEmail("ok@x.com");
        existing.setProvider(AuthProvider.LOCAL);
        existing.setActive(true);
        existing.setPasswordHash("mine");
        when(userRepository.findByEmail("ok@x.com")).thenReturn(Optional.of(existing));

        User u = provisioner.findOrCreate("ok@x.com", AuthProvider.GOOGLE, "A", "B");

        assertEquals("mine", u.getPasswordHash());
        verifyNoInteractions(verificationTokenRepository);
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void inactiveNonLocalAccountStaysInactive() {
        User existing = new User();
        existing.setEmail("banned@x.com");
        existing.setProvider(AuthProvider.GOOGLE);
        existing.setActive(false);
        when(userRepository.findByEmail("banned@x.com")).thenReturn(Optional.of(existing));

        User u = provisioner.findOrCreate("banned@x.com", AuthProvider.GOOGLE, "A", "B");

        assertFalse(u.isActive());
    }
}
