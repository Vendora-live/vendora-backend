package com.vendora.enums;

import com.vendora.entities.Coupon;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class CouponStatusTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 12, 0);

    private Coupon coupon(boolean active, LocalDateTime expiry, Integer limit, int used) {
        Coupon c = new Coupon();
        c.setActive(active);
        c.setExpiryDate(expiry);
        c.setUsageLimit(limit);
        c.setUsageCount(used);
        return c;
    }

    @Test
    void active_when_enabled_not_expired_and_under_limit() {
        assertEquals(CouponStatus.ACTIVE, CouponStatus.of(coupon(true, NOW.plusDays(1), 50, 1), NOW));
        assertEquals(CouponStatus.ACTIVE, CouponStatus.of(coupon(true, null, null, 999), NOW));
    }

    @Test
    void expired_when_expiry_date_is_past() {
        assertEquals(CouponStatus.EXPIRED, CouponStatus.of(coupon(true, NOW.minusDays(1), 50, 1), NOW));
    }

    @Test
    void limit_reached_when_usage_hits_the_limit() {
        assertEquals(CouponStatus.LIMIT_REACHED, CouponStatus.of(coupon(true, null, 50, 50), NOW));
    }

    @Test
    void inactive_wins_over_everything_then_expired_over_limit() {
        assertEquals(CouponStatus.INACTIVE, CouponStatus.of(coupon(false, NOW.minusDays(1), 1, 1), NOW));
        assertEquals(CouponStatus.EXPIRED, CouponStatus.of(coupon(true, NOW.minusDays(1), 1, 1), NOW));
    }
}
