package com.vendora.coupon;

import com.vendora.coupon.dto.DtoCreateCouponRequest;
import com.vendora.cart.dto.DtoCart;
import com.vendora.coupon.dto.DtoCouponResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface ICouponService {

    DtoCouponResponse createCoupon(DtoCreateCouponRequest request, Long userId);

    RestPageableEntity<DtoCouponResponse> getMyCoupons(Long userId, RestPageableRequest request);

    void deleteCoupon(Long couponId, Long userId);

    DtoCart applyCouponToCart(Long userId, String code);

    DtoCart removeCouponFromCart(Long userId);
}
