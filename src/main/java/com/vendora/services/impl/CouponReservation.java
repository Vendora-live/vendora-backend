package com.vendora.services.impl;

import com.vendora.entities.Coupon;
import com.vendora.entities.CouponUsage;
import com.vendora.entities.User;
import com.vendora.enums.CouponUsageStatus;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.CouponRepository;
import com.vendora.repositories.CouponUsageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * A coupon on an unpaid order is only reserved: it holds a slot of the usage limit but is not
 * counted. Payment turns it into a counted use; cancelling or expiring the order frees it.
 */
@Component
@RequiredArgsConstructor
public class CouponReservation {

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;

    /** Paid uses plus open reservations have reached the limit. */
    public boolean isFull(Coupon coupon) {
        if (coupon.getUsageLimit() == null) return false;
        long reserved = couponUsageRepository.countByCouponIdAndStatus(coupon.getId(), CouponUsageStatus.RESERVED);
        return coupon.getUsageCount() + reserved >= coupon.getUsageLimit();
    }

    public void reserve(Coupon coupon, User user, Long orderId) {
        if (isFull(coupon)) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_USAGE_LIMIT_REACHED, coupon.getCode()));
        }
        CouponUsage usage = new CouponUsage();
        usage.setCoupon(coupon);
        usage.setUser(user);
        usage.setOrderId(orderId);
        usage.setStatus(CouponUsageStatus.RESERVED);
        couponUsageRepository.save(usage);
    }

    /** Order paid: the reservation becomes a counted use. */
    public void confirm(Long orderId) {
        couponUsageRepository.findByOrderId(orderId)
                .filter(usage -> usage.getStatus() == CouponUsageStatus.RESERVED)
                .ifPresent(usage -> {
                    usage.setStatus(CouponUsageStatus.USED);
                    Coupon coupon = usage.getCoupon();
                    coupon.setUsageCount(coupon.getUsageCount() + 1);
                    couponRepository.save(coupon);
                    couponUsageRepository.save(usage);
                });
    }

    /** Order cancelled before payment: the buyer gets the coupon back. */
    public void release(Long orderId) {
        couponUsageRepository.findByOrderId(orderId)
                .filter(usage -> usage.getStatus() == CouponUsageStatus.RESERVED)
                .ifPresent(couponUsageRepository::delete);
    }
}
