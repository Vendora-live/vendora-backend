package com.vendora.coupon;

import com.vendora.coupon.domain.Coupon;
import com.vendora.coupon.domain.CouponType;
import com.vendora.coupon.domain.CouponUsage;
import com.vendora.account.domain.User;
import com.vendora.coupon.domain.CouponUsageStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.coupon.internal.CouponRepository;
import com.vendora.coupon.internal.CouponUsageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.Function;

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

    /**
     * Throws the matching COUPON_* error unless the user may use the coupon on items from the
     * coupon's store adding up to storeSubtotal. enteredCode is quoted by the minimum-order error.
     */
    public void validate(Coupon coupon, Long userId, BigDecimal storeSubtotal, String enteredCode) {
        if (!coupon.isActive()) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_INACTIVE, coupon.getCode()));
        }
        if (coupon.getExpiryDate() != null && coupon.getExpiryDate().isBefore(LocalDateTime.now())) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_EXPIRED, coupon.getCode()));
        }
        if (isFull(coupon)) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_USAGE_LIMIT_REACHED, coupon.getCode()));
        }
        if (couponUsageRepository.existsByCouponIdAndUserId(coupon.getId(), userId)) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_ALREADY_USED, coupon.getCode()));
        }

        BigDecimal minOrder = coupon.getMinOrderAmount() != null ? coupon.getMinOrderAmount() : BigDecimal.ZERO;
        if (storeSubtotal.compareTo(minOrder) < 0) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_MIN_ORDER_NOT_MET, enteredCode));
        }
    }

    /**
     * Order time: locks the coupon row (concurrent orders queue here, so the last slot goes to one
     * buyer) and runs the same checks as applying it to a cart, against current prices.
     * {@code storeSubtotalOf} gives the buyer's item total for the coupon's store.
     * Empty when the code no longer exists or the buyer has no items from the coupon's store:
     * the coupon is then ignored and not used up.
     */
    public Optional<LockedCoupon> lockForOrder(String code, Long userId, Function<Long, BigDecimal> storeSubtotalOf) {
        Optional<Coupon> locked = couponRepository.findForUpdateByCodeIgnoreCase(code);
        if (locked.isEmpty()) return Optional.empty();
        Coupon coupon = locked.get();
        BigDecimal storeSubtotal = storeSubtotalOf.apply(coupon.getStore().getId());
        if (storeSubtotal.signum() <= 0) return Optional.empty();
        validate(coupon, userId, storeSubtotal, code);
        return Optional.of(new LockedCoupon(coupon));
    }

    /** Discount of a locked coupon on the buyer's items from the coupon's store. */
    public BigDecimal discount(LockedCoupon locked, BigDecimal storeSubtotal) {
        return discount(locked.coupon(), storeSubtotal);
    }

    public BigDecimal discount(Coupon coupon, BigDecimal storeSubtotal) {
        if (coupon.getType() == CouponType.PERCENTAGE) {
            return storeSubtotal
                    .multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return coupon.getDiscountValue().min(storeSubtotal);
    }

    public void reserve(LockedCoupon locked, User user, Long orderId) {
        reserve(locked.coupon(), user, orderId);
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
                    couponUsageRepository.save(usage);
                    // Not through the entity: its in-memory count may be stale and would be flushed over the real one.
                    couponRepository.incrementUsageCount(usage.getCoupon().getId());
                });
    }

    /** Order cancelled before payment: the buyer gets the coupon back. */
    public void release(Long orderId) {
        couponUsageRepository.findByOrderId(orderId)
                .filter(usage -> usage.getStatus() == CouponUsageStatus.RESERVED)
                .ifPresent(couponUsageRepository::delete);
    }
}
