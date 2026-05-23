package com.vendora.controllers;

import com.vendora.dto.request.DtoApplyCouponRequest;
import com.vendora.dto.request.DtoCreateCouponRequest;
import com.vendora.dto.response.DtoCart;
import com.vendora.dto.response.DtoCouponResponse;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCouponController {

    RootEntity<DtoCouponResponse> createCoupon(UserDetails userDetails, DtoCreateCouponRequest request);

    RootEntity<RestPageableEntity<DtoCouponResponse>> getMyCoupons(UserDetails userDetails, RestPageableRequest request);

    RootEntity<Void> deleteCoupon(UserDetails userDetails, Long couponId);

    RootEntity<DtoCart> applyCoupon(UserDetails userDetails, DtoApplyCouponRequest request);

    RootEntity<DtoCart> removeCoupon(UserDetails userDetails);
}
