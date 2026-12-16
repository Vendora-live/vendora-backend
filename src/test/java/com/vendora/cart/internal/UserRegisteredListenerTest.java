package com.vendora.cart.internal;

import com.vendora.account.UserRegistered;
import com.vendora.account.domain.User;
import com.vendora.cart.domain.Cart;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserRegisteredListenerTest {

    private CartRepository cartRepository;
    private EntityManager entityManager;
    private UserRegisteredListener listener;

    @BeforeEach
    void setUp() {
        cartRepository = mock(CartRepository.class);
        entityManager = mock(EntityManager.class);
        listener = new UserRegisteredListener(cartRepository, entityManager);
    }

    @Test
    void a_registered_user_gets_an_empty_cart() {
        User user = new User();
        when(entityManager.getReference(User.class, 5L)).thenReturn(user);

        listener.onUserRegistered(new UserRegistered(5L));

        ArgumentCaptor<Cart> saved = ArgumentCaptor.forClass(Cart.class);
        verify(cartRepository).save(saved.capture());
        assertSame(user, saved.getValue().getUser());
        assertEquals(0, BigDecimal.ZERO.compareTo(saved.getValue().getTotalPrice()));
    }

    @Test
    void a_failing_cart_save_reaches_the_publisher_so_the_registration_rolls_back() {
        when(cartRepository.save(any(Cart.class))).thenThrow(new IllegalStateException("db down"));

        assertThrows(IllegalStateException.class, () -> listener.onUserRegistered(new UserRegistered(5L)));
    }
}
