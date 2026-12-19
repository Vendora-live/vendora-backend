package com.vendora.cart.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.cart.dto.DtoCart;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.domain.CartItem;
import com.vendora.coupon.domain.Coupon;
import com.vendora.catalog.domain.Product;
import com.vendora.account.domain.User;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.catalog.IProductService;
import com.vendora.coupon.ICouponService;
import com.vendora.account.IUserService;
import com.vendora.cart.ICartService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CartServiceImpl implements ICartService {

    private final CartRepository cartRepository;
    private final IProductService productService;
    private final IUserService userService;
    private final CartMapper cartMapper;
    private final ICouponService couponService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String CART_KEY_PREFIX = "cart:user:";
    private static final Duration CART_TTL = Duration.ofMinutes(30);

    @Override
    public DtoCart findCartByUserId(Long userId) {
        String key = CART_KEY_PREFIX + userId;
        String cached = readCartFromCache(key);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, DtoCart.class);
            } catch (JsonProcessingException ignored) {}
        }
        Cart cart = getCart(userId);
        DtoCart dto = cartMapper.toDto(cart);
        putCartInCache(key, dto);
        return dto;
    }

    @Override
    public RestPageableEntity<DtoCart> findAllCarts(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Cart> cartPage = cartRepository.findAll(pageable);

        List<DtoCart> dtoList = cartPage.getContent().stream()
                .map(cartMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(cartPage, dtoList);
    }

    @Override
    @Transactional
    public DtoCart addItemToCart(Long userId, DtoCartItemRequest itemRequest) {
        Cart cart = getCart(userId);
        Product product = productService.getProduct(itemRequest.getProductId());

        updateOrAddCartItem(cart, product, itemRequest.getQuantity());
        calculateAndSetCartTotals(cart);

        DtoCart dto = cartMapper.toDto(cartRepository.save(cart));
        putCartInCache(CART_KEY_PREFIX + userId, dto);
        return dto;
    }

    @Override
    @Transactional
    public DtoCart updateQuantity(Long userId, Long itemId, int quantity) {
        Cart cart = getCart(userId);

        CartItem itemToUpdate = cart.getCartItems().stream()
                .filter(item -> item.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.ITEM_NOT_FOUND, itemId.toString())));

        if (quantity <= 0) {
            cart.getCartItems().remove(itemToUpdate);
        } else {
            itemToUpdate.setQuantity(quantity);
        }

        calculateAndSetCartTotals(cart);
        DtoCart dto = cartMapper.toDto(cartRepository.save(cart));
        putCartInCache(CART_KEY_PREFIX + userId, dto);
        return dto;
    }

    @Override
    @Transactional
    public DtoCart removeItem(Long userId, Long itemId) {
        Cart cart = getCart(userId);
        cart.getCartItems().removeIf(item -> item.getId().equals(itemId));
        calculateAndSetCartTotals(cart);
        DtoCart dto = cartMapper.toDto(cartRepository.save(cart));
        putCartInCache(CART_KEY_PREFIX + userId, dto);
        return dto;
    }

    @Override
    @Transactional
    public DtoCart applyCouponToCart(Long userId, String code) {
        Cart cart = getCart(userId);

        Coupon coupon = couponService.findCoupon(code)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.COUPON_NOT_FOUND, code)));

        BigDecimal storeSubtotal = storeSubtotal(cart, coupon.getStore().getId());
        couponService.validateApplicable(coupon, userId, storeSubtotal, code);

        cart.setAppliedCouponCode(coupon.getCode());
        cart.setDiscountAmount(couponService.calculateDiscount(coupon, storeSubtotal));

        DtoCart dto = cartMapper.toDto(cartRepository.save(cart));
        putCartInCache(CART_KEY_PREFIX + userId, dto);
        return dto;
    }

    @Override
    @Transactional
    public DtoCart removeCouponFromCart(Long userId) {
        Cart cart = getCart(userId);
        cart.setAppliedCouponCode(null);
        cart.setDiscountAmount(BigDecimal.ZERO);

        DtoCart dto = cartMapper.toDto(cartRepository.save(cart));
        putCartInCache(CART_KEY_PREFIX + userId, dto);
        return dto;
    }

    @Override
    @Transactional
    public void clearCart(Long userId) {
        Cart cart = getCart(userId);
        cart.getCartItems().clear();
        cart.setTotalPrice(BigDecimal.ZERO);
        cart.setAppliedCouponCode(null);
        cart.setDiscountAmount(BigDecimal.ZERO);
        cartRepository.save(cart);
        evictCartCache(userId);
    }

    @Override
    @Transactional
    public void adminDeleteCart(Long cartId) {
        Cart cart = getCart(cartId);
        cartRepository.delete(cart);
    }

    @Override
    @Transactional
    public Cart findEntityCartByUserId(Long userId) {
        return cartRepository.findByUserId(userId)
                .orElseGet(() -> {
                    User user = userService.getUser(userId);

                    Cart newCart = new Cart();
                    newCart.setUser(user);
                    newCart.setTotalPrice(BigDecimal.ZERO);
                    newCart.setCartItems(new ArrayList<>());
                    return cartRepository.save(newCart);
                });
    }

    @Override
    @Transactional
    public Cart findEntityCartByUserIdForUpdate(Long userId) {
        return cartRepository.findByUserIdForUpdate(userId)
                .orElseGet(() -> findEntityCartByUserId(userId));
    }

    private Cart getCart(Long userId) {
        return cartRepository.findByUserId(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));
    }

    private void updateOrAddCartItem(Cart cart, Product product, int quantity) {
        Optional<CartItem> existingItem = cart.getCartItems().stream()
                .filter(item -> item.getProduct().getId().equals(product.getId()))
                .findFirst();

        if (existingItem.isPresent()) {
            existingItem.get().setQuantity(existingItem.get().getQuantity() + quantity);
        } else {
            CartItem newItem = new CartItem();
            newItem.setQuantity(quantity);
            newItem.setCart(cart);
            newItem.setProduct(product);
            cart.getCartItems().add(newItem);
        }
    }

    private void calculateAndSetCartTotals(Cart cart) {
        BigDecimal total = cart.getCartItems().stream()
                .map(item -> item.getProduct().getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        cart.setTotalPrice(total);

        if (cart.getAppliedCouponCode() != null) {
            couponService.findCoupon(cart.getAppliedCouponCode()).ifPresentOrElse(coupon -> {
                boolean expired = coupon.getExpiryDate() != null && coupon.getExpiryDate().isBefore(LocalDateTime.now());
                if (!coupon.isActive() || expired) {
                    cart.setAppliedCouponCode(null);
                    cart.setDiscountAmount(BigDecimal.ZERO);
                    return;
                }
                cart.setDiscountAmount(couponService.calculateDiscount(coupon,
                        storeSubtotal(cart, coupon.getStore().getId())));
            }, () -> {
                cart.setAppliedCouponCode(null);
                cart.setDiscountAmount(BigDecimal.ZERO);
            });
        }
    }

    private BigDecimal storeSubtotal(Cart cart, Long storeId) {
        return cart.getCartItems().stream()
                .filter(item -> item.getProduct().getStore().getId().equals(storeId))
                .map(item -> item.getProduct().getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void evictCartCache(Long userId) {
        try {
            redisTemplate.delete(CART_KEY_PREFIX + userId);
        } catch (DataAccessException e) {
            log.warn("[Cache] Redis unavailable, cart cache not evicted for user {}: {}", userId, e.getMessage());
        }
    }

    // Cache-aside: Redis only speeds reads up; if it is down we fall back to the database.
    private String readCartFromCache(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (DataAccessException e) {
            log.warn("[Cache] Redis unavailable, reading cart from database: {}", e.getMessage());
            return null;
        }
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


    @Override
    public void deleteForUser(Long userId) {
        cartRepository.findByUserId(userId).ifPresent(cartRepository::delete);
        evictCartCache(userId);
    }
}
