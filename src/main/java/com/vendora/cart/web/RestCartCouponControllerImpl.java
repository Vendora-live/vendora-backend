package com.vendora.cart.web;

import com.vendora.cart.ICartService;
import com.vendora.cart.dto.DtoCart;
import com.vendora.coupon.dto.DtoApplyCouponRequest;
import com.vendora.shared.utils.RootEntity;
import com.vendora.shared.web.RestBaseController;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/coupons")
@RequiredArgsConstructor
public class RestCartCouponControllerImpl extends RestBaseController implements IRestCartCouponController {

    private final ICartService cartService;

    @PostMapping("/apply")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoCart> applyCoupon(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid DtoApplyCouponRequest request) {
        return ok(cartService.applyCouponToCart(getUserIdByToken(userDetails), request.getCode()));
    }

    @DeleteMapping("/remove")
    @PreAuthorize("hasRole('INDIVIDUAL')")
    @Override
    public RootEntity<DtoCart> removeCoupon(@AuthenticationPrincipal UserDetails userDetails) {
        return ok(cartService.removeCouponFromCart(getUserIdByToken(userDetails)));
    }
}
