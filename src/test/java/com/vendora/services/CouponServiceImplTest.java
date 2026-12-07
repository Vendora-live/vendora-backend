package com.vendora.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.dto.response.DtoCart;
import com.vendora.entities.Cart;
import com.vendora.mapper.CartMapper;
import com.vendora.repositories.CartRepository;
import com.vendora.services.impl.CouponServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponServiceImplTest {

    @Mock CartRepository cartRepository;
    @Mock CartMapper cartMapper;
    @Mock StringRedisTemplate redisTemplate;
    @Mock ObjectMapper objectMapper;
    @Mock ValueOperations<String, String> valueOps;

    @Mock com.vendora.repositories.StoreRepository storeRepository;
    @Mock com.vendora.repositories.CouponRepository couponRepository;

    @InjectMocks CouponServiceImpl couponService;

    @Test
    void myCoupons_carry_computed_status() {
        com.vendora.entities.Store store = new com.vendora.entities.Store();
        store.setId(3L);
        com.vendora.entities.Coupon expired = new com.vendora.entities.Coupon();
        expired.setStore(store);
        expired.setExpiryDate(java.time.LocalDateTime.now().minusDays(1));
        when(storeRepository.findAllByOwnerId(eq(1L), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(store)));
        when(couponRepository.findByStoreIdOrderByCreatedAtDesc(eq(3L), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(expired),
                        org.springframework.data.domain.PageRequest.of(0, 10), 1));

        var request = new com.vendora.utils.RestPageableRequest();
        request.setPageSize(10);
        var page = couponService.getMyCoupons(1L, request);

        org.junit.jupiter.api.Assertions.assertEquals(
                com.vendora.enums.CouponStatus.EXPIRED, page.getContent().get(0).getStatus());
    }

    @Test
    void removeCoupon_succeeds_when_redis_is_down() throws JsonProcessingException {
        Cart cart = new Cart();
        DtoCart dto = new DtoCart();
        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));
        when(cartRepository.save(cart)).thenReturn(cart);
        when(cartMapper.toDto(cart)).thenReturn(dto);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        doThrow(new RedisConnectionFailureException("down"))
                .when(valueOps).set(anyString(), anyString(), any(Duration.class));

        assertSame(dto, couponService.removeCouponFromCart(1L));
    }
}
