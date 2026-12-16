package com.vendora.coupon.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.coupon.dto.DtoCreateCouponRequest;
import com.vendora.cart.dto.DtoCart;
import com.vendora.coupon.dto.DtoCouponResponse;
import com.vendora.cart.domain.Cart;
import com.vendora.coupon.domain.Coupon;
import com.vendora.store.domain.Store;
import com.vendora.coupon.domain.CouponStatus;
import com.vendora.coupon.domain.CouponType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.cart.internal.CartMapper;
import com.vendora.account.internal.UserRepository;
import com.vendora.cart.internal.CartRepository;
import com.vendora.store.internal.StoreRepository;
import com.vendora.coupon.ICouponService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.coupon.CouponReservation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class CouponServiceImpl implements ICouponService {

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;
    private final CouponReservation couponReservation;
    private final CartRepository cartRepository;
    private final CartMapper cartMapper;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String CART_KEY_PREFIX = "cart:user:";
    private static final Duration CART_TTL = Duration.ofMinutes(30);

    @Override
    @Transactional
    public DtoCouponResponse createCoupon(DtoCreateCouponRequest request, Long userId) {
        if (couponRepository.existsByCodeIgnoreCase(request.getCode())) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_CODE_EXISTS, request.getCode()));
        }

        Store store = storeRepository.findAllByOwnerId(userId, Pageable.unpaged()).getContent().stream()
                .findFirst()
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
        Store store = storeRepository.findAllByOwnerId(userId, Pageable.unpaged()).getContent().stream()
                .findFirst()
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
    @Transactional
    public DtoCart applyCouponToCart(Long userId, String code) {
        Cart cart = getCartByUserId(userId);

        Coupon coupon = couponRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.COUPON_NOT_FOUND, code)));

        validateCoupon(coupon, userId);

        BigDecimal storeSubtotal = calculateStoreSubtotal(cart, coupon.getStore().getId());

        BigDecimal minOrder = coupon.getMinOrderAmount() != null ? coupon.getMinOrderAmount() : BigDecimal.ZERO;
        if (storeSubtotal.compareTo(minOrder) < 0) {
            throw new BaseException(new ErrorMessage(MessageType.COUPON_MIN_ORDER_NOT_MET, code));
        }

        BigDecimal discount = calculateDiscount(coupon, storeSubtotal);

        cart.setAppliedCouponCode(coupon.getCode());
        cart.setDiscountAmount(discount);

        DtoCart dto = cartMapper.toDto(cartRepository.save(cart));
        putCartInCache(CART_KEY_PREFIX + userId, dto);
        return dto;
    }

    @Override
    @Transactional
    public DtoCart removeCouponFromCart(Long userId) {
        Cart cart = getCartByUserId(userId);
        cart.setAppliedCouponCode(null);
        cart.setDiscountAmount(BigDecimal.ZERO);

        DtoCart dto = cartMapper.toDto(cartRepository.save(cart));
        putCartInCache(CART_KEY_PREFIX + userId, dto);
        return dto;
    }

    private void validateCoupon(Coupon coupon, Long userId) {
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
    }

    private BigDecimal calculateStoreSubtotal(Cart cart, Long storeId) {
        return cart.getCartItems().stream()
                .filter(item -> item.getProduct().getStore().getId().equals(storeId))
                .map(item -> item.getProduct().getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateDiscount(Coupon coupon, BigDecimal storeSubtotal) {
        if (coupon.getType() == CouponType.PERCENTAGE) {
            return storeSubtotal
                    .multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } else {
            return coupon.getDiscountValue().min(storeSubtotal);
        }
    }

    private Cart getCartByUserId(Long userId) {
        return cartRepository.findByUserId(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));
    }

    private void putCartInCache(String key, DtoCart dto) {
        try {
            String json = objectMapper.writeValueAsString(dto);
            redisTemplate.opsForValue().set(key, json, CART_TTL);
        } catch (JsonProcessingException ignored) {
        } catch (DataAccessException e) {
            log.warn("[Cache] Redis unavailable, cart not cached: {}", e.getMessage());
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
