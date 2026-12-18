package com.vendora.coupon;

import com.vendora.coupon.domain.Coupon;

/** A coupon locked and validated for one order. Opaque outside the coupon module. */
public final class LockedCoupon {

    private final Coupon coupon;

    LockedCoupon(Coupon coupon) {
        this.coupon = coupon;
    }

    Coupon coupon() {
        return coupon;
    }

    public String code() {
        return coupon.getCode();
    }

    public Long storeId() {
        return coupon.getStore().getId();
    }
}
