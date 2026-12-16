package com.vendora.coupon.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.coupon.dto.DtoApplyCouponRequest;
import com.vendora.coupon.dto.DtoCreateCouponRequest;
import com.vendora.cart.dto.DtoCart;
import com.vendora.coupon.dto.DtoCouponResponse;
import com.vendora.account.domain.User;
import com.vendora.coupon.ICouponService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/coupons")
@RequiredArgsConstructor
public class RestCouponControllerImpl extends RestBaseController implements IRestCouponController {

    private final ICouponService couponService;

    @PostMapping
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<DtoCouponResponse> createCoupon(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid DtoCreateCouponRequest request) {
        return ok(couponService.createCoupon(request, getUserId(userDetails)));
    }

    @GetMapping("/my-store")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<RestPageableEntity<DtoCouponResponse>> getMyCoupons(
            @AuthenticationPrincipal UserDetails userDetails,
            @ModelAttribute RestPageableRequest request) {
        return ok(couponService.getMyCoupons(getUserId(userDetails), request));
    }

    @DeleteMapping("/{couponId}")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<Void> deleteCoupon(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long couponId) {
        couponService.deleteCoupon(couponId, getUserId(userDetails));
        return ok();
    }

    @PostMapping("/apply")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoCart> applyCoupon(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid DtoApplyCouponRequest request) {
        return ok(couponService.applyCouponToCart(getUserId(userDetails), request.getCode()));
    }

    @DeleteMapping("/remove")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoCart> removeCoupon(@AuthenticationPrincipal UserDetails userDetails) {
        return ok(couponService.removeCouponFromCart(getUserId(userDetails)));
    }

    private Long getUserId(UserDetails userDetails) {
        return ((User) userDetails).getId();
    }
}
