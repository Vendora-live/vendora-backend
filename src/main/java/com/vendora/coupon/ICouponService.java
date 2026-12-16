package com.vendora.coupon;

import com.vendora.coupon.domain.Coupon;
import com.vendora.coupon.dto.DtoCreateCouponRequest;
import com.vendora.coupon.dto.DtoCouponResponse;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.math.BigDecimal;
import java.util.Optional;

public interface ICouponService {

    DtoCouponResponse createCoupon(DtoCreateCouponRequest request, Long userId);

    RestPageableEntity<DtoCouponResponse> getMyCoupons(Long userId, RestPageableRequest request);

    void deleteCoupon(Long couponId, Long userId);

    Optional<Coupon> findCoupon(String code);

    /**
     * Throws the matching COUPON_* error unless the user may apply the coupon to a cart whose
     * items from the coupon's store add up to storeSubtotal. enteredCode is the code as the
     * user typed it; the minimum-order error quotes it.
     */
    void validateApplicable(Coupon coupon, Long userId, BigDecimal storeSubtotal, String enteredCode);

    BigDecimal calculateDiscount(Coupon coupon, BigDecimal storeSubtotal);
}
