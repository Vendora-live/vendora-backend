package com.vendora.coupon.web;

import com.vendora.coupon.dto.DtoCreateCouponRequest;
import com.vendora.coupon.dto.DtoCouponResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCouponController {

    RootEntity<DtoCouponResponse> createCoupon(UserDetails userDetails, DtoCreateCouponRequest request);

    RootEntity<RestPageableEntity<DtoCouponResponse>> getMyCoupons(UserDetails userDetails, RestPageableRequest request);

    RootEntity<Void> deleteCoupon(UserDetails userDetails, Long couponId);
}
