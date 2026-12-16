package com.vendora.cart.internal;

import com.vendora.cart.domain.Cart;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CartDeleteForUserTest {

    @Mock CartRepository cartRepository;
    @Mock StringRedisTemplate redisTemplate;

    @InjectMocks CartServiceImpl cartService;

    @Test
    void removes_the_cart_of_the_user() {
        Cart cart = new Cart();
        when(cartRepository.findByUserId(9L)).thenReturn(Optional.of(cart));

        cartService.deleteForUser(9L);

        verify(cartRepository).delete(cart);
    }

    @Test
    void a_user_without_a_cart_is_fine() {
        when(cartRepository.findByUserId(9L)).thenReturn(Optional.empty());

        cartService.deleteForUser(9L);

        verify(cartRepository, never()).delete(any(Cart.class));
    }

    @Test
    void drops_the_cached_cart() {
        when(cartRepository.findByUserId(9L)).thenReturn(Optional.empty());

        cartService.deleteForUser(9L);

        verify(redisTemplate).delete("cart:user:9");
    }

    @Test
    void succeeds_when_redis_is_down() {
        when(cartRepository.findByUserId(9L)).thenReturn(Optional.of(new Cart()));
        when(redisTemplate.delete(anyString())).thenThrow(new RedisConnectionFailureException("down"));

        assertDoesNotThrow(() -> cartService.deleteForUser(9L));
    }
}
