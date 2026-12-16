package com.vendora.coupon.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponServiceImplTest {

    @Mock com.vendora.store.IStoreService storeService;
    @Mock com.vendora.coupon.internal.CouponRepository couponRepository;

    @InjectMocks CouponServiceImpl couponService;

    @Test
    void myCoupons_carry_computed_status() {
        com.vendora.store.domain.Store store = new com.vendora.store.domain.Store();
        store.setId(3L);
        com.vendora.coupon.domain.Coupon expired = new com.vendora.coupon.domain.Coupon();
        expired.setStore(store);
        expired.setExpiryDate(java.time.LocalDateTime.now().minusDays(1));
        when(storeService.findFirstByOwnerId(1L)).thenReturn(Optional.of(store));
        when(couponRepository.findByStoreIdOrderByCreatedAtDesc(eq(3L), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(expired),
                        org.springframework.data.domain.PageRequest.of(0, 10), 1));

        var request = new com.vendora.shared.utils.RestPageableRequest();
        request.setPageSize(10);
        var page = couponService.getMyCoupons(1L, request);

        org.junit.jupiter.api.Assertions.assertEquals(
                com.vendora.coupon.domain.CouponStatus.EXPIRED, page.getContent().get(0).getStatus());
    }
}
