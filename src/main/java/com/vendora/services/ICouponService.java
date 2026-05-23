package com.vendora.services;

import com.vendora.dto.request.DtoCreateCouponRequest;
import com.vendora.dto.response.DtoCart;
import com.vendora.dto.response.DtoCouponResponse;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface ICouponService {

    DtoCouponResponse createCoupon(DtoCreateCouponRequest request, Long userId);

    RestPageableEntity<DtoCouponResponse> getMyCoupons(Long userId, RestPageableRequest request);

    void deleteCoupon(Long couponId, Long userId);

    DtoCart applyCouponToCart(Long userId, String code);

    DtoCart removeCouponFromCart(Long userId);
}
