package com.vendora.coupon.internal;

import com.vendora.coupon.dto.DtoCreateCouponRequest;
import com.vendora.coupon.dto.DtoCouponResponse;
import com.vendora.coupon.domain.Coupon;
import com.vendora.store.domain.Store;
import com.vendora.coupon.domain.CouponStatus;
import com.vendora.coupon.domain.CouponType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.store.IStoreService;
import com.vendora.coupon.ICouponService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.coupon.CouponReservation;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CouponServiceImpl implements ICouponService {

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;
    private final CouponReservation couponReservation;
    private final IStoreService storeService;

    @Override
    @Transactional
    public DtoCouponResponse createCoupon(DtoCreateCouponRequest request, Long userId) {
        if (couponRepository.existsByCodeIgnoreCase(request.getCode())) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_CODE_EXISTS, request.getCode()));
        }

        Store store = storeService.findFirstByOwnerId(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, userId.toString())));

        Coupon coupon = new Coupon();
        coupon.setCode(request.getCode().toUpperCase());
        coupon.setType(request.getType());
        coupon.setDiscountValue(request.getDiscountValue());
        coupon.setMinOrderAmount(request.getMinOrderAmount() != null ? request.getMinOrderAmount() : BigDecimal.ZERO);
        coupon.setExpiryDate(request.getExpiryDate());
        coupon.setUsageLimit(request.getUsageLimit());
        coupon.setStore(store);

        return toDto(couponRepository.save(coupon));
    }

    @Override
    public RestPageableEntity<DtoCouponResponse> getMyCoupons(Long userId, RestPageableRequest request) {
        Store store = storeService.findFirstByOwnerId(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, userId.toString())));

        Pageable pageable = PagerUtil.toPageable(request);
        Page<Coupon> page = couponRepository.findByStoreIdOrderByCreatedAtDesc(store.getId(), pageable);
        List<DtoCouponResponse> dtoList = page.getContent().stream().map(this::toDto).toList();
        return PagerUtil.toPageableResponse(page, dtoList);
    }

    @Override
    @Transactional
    public void deleteCoupon(Long couponId, Long userId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.COUPON_NOT_FOUND, couponId.toString())));

        if (!coupon.getStore().getOwner().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_NOT_OWNED, couponId.toString()));
        }

        couponRepository.delete(coupon);
    }

    @Override
    public Optional<Coupon> findCoupon(String code) {
        return couponRepository.findByCodeIgnoreCase(code);
    }

    @Override
    public void validateApplicable(Coupon coupon, Long userId, BigDecimal storeSubtotal, String enteredCode) {
        if (!coupon.isActive()) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_INACTIVE, coupon.getCode()));
        }
        if (coupon.getExpiryDate() != null && coupon.getExpiryDate().isBefore(LocalDateTime.now())) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_EXPIRED, coupon.getCode()));
        }
        if (couponReservation.isFull(coupon)) {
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

    @Override
    public BigDecimal calculateDiscount(Coupon coupon, BigDecimal storeSubtotal) {
        if (coupon.getType() == CouponType.PERCENTAGE) {
            return storeSubtotal
                    .multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } else {
            return coupon.getDiscountValue().min(storeSubtotal);
        }
    }

    private DtoCouponResponse toDto(Coupon coupon) {
        DtoCouponResponse dto = new DtoCouponResponse();
        BeanUtils.copyProperties(coupon, dto);
        dto.setStoreId(coupon.getStore().getId());
        dto.setStoreName(coupon.getStore().getName());
        dto.setStatus(CouponStatus.of(coupon, LocalDateTime.now()));
        return dto;
    }
}
