package com.vendora.account.internal;

import com.vendora.account.domain.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserDeleteForUserTest {

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock VerificationTokenRepository verificationTokenRepository;
    @Mock AddressRepository addressRepository;

    @InjectMocks UserServiceImpl userService;

    @Test
    void removes_tokens_and_addresses_and_then_the_user_row() {
        User user = new User();
        when(userRepository.getReferenceById(9L)).thenReturn(user);

        userService.deleteForUser(9L);

        InOrder order = inOrder(refreshTokenRepository, verificationTokenRepository, addressRepository, userRepository);
        order.verify(refreshTokenRepository).deleteAllByUser(user);
        order.verify(verificationTokenRepository).deleteAllByUser(user);
        order.verify(addressRepository).deleteAllByUserId(9L);
        order.verify(userRepository).delete(user);
    }
}
