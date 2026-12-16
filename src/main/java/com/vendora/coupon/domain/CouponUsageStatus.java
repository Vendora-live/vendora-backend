package com.vendora.coupon.domain;

/** RESERVED while the order waits for payment, USED once it is paid (only then counted). */
public enum CouponUsageStatus {
    RESERVED,
    USED
}
