package com.vendora.cart.web;

import com.vendora.cart.dto.DtoCart;
import com.vendora.coupon.dto.DtoApplyCouponRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCartCouponController {

    RootEntity<DtoCart> applyCoupon(UserDetails userDetails, DtoApplyCouponRequest request);

    RootEntity<DtoCart> removeCoupon(UserDetails userDetails);
}
