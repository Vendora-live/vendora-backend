package com.vendora.enums;

import com.vendora.entities.Coupon;

import java.time.LocalDateTime;

/** Display status computed on read; same precedence as coupon validation on apply. */
public enum CouponStatus {
    ACTIVE,
    INACTIVE,
    EXPIRED,
    LIMIT_REACHED;

    public static CouponStatus of(Coupon coupon, LocalDateTime now) {
        if (!coupon.isActive()) return INACTIVE;
        if (coupon.getExpiryDate() != null && coupon.getExpiryDate().isBefore(now)) return EXPIRED;
        if (coupon.getUsageLimit() != null && coupon.getUsageCount() >= coupon.getUsageLimit()) return LIMIT_REACHED;
        return ACTIVE;
    }
}
