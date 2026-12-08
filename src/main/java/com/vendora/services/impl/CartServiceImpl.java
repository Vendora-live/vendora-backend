package com.vendora.services.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.dto.request.DtoCartItemRequest;
import com.vendora.dto.response.DtoCart;
import com.vendora.entities.Cart;
import com.vendora.entities.CartItem;
import com.vendora.entities.Coupon;
import com.vendora.entities.Product;
import com.vendora.entities.User;
import com.vendora.enums.CouponType;
import com.vendora.mapper.CartMapper;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.CartRepository;
import com.vendora.repositories.CouponRepository;
import com.vendora.repositories.ProductRepository;
import com.vendora.repositories.UserRepository;
import com.vendora.services.ICartService;
import com.vendora.utils.PagerUtil;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final CartMapper cartMapper;
    private final CouponRepository couponRepository;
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
        Product product = getProduct(itemRequest.getProductId());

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
    public void clearCart(Long userId) {
        Cart cart = getCart(userId);
        cart.getCartItems().clear();
        cart.setTotalPrice(BigDecimal.ZERO);
        cart.setAppliedCouponCode(null);
        cart.setDiscountAmount(BigDecimal.ZERO);
        cartRepository.save(cart);
        try {
            redisTemplate.delete(CART_KEY_PREFIX + userId);
        } catch (DataAccessException e) {
            log.warn("[Cache] Redis unavailable, cart cache not evicted for user {}: {}", userId, e.getMessage());
        }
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
                    User user = userRepository.findById(userId)
                            .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

                    Cart newCart = new Cart();
                    newCart.setUser(user);
                    newCart.setTotalPrice(BigDecimal.ZERO);
                    newCart.setCartItems(new ArrayList<>());
                    return cartRepository.save(newCart);
                });
    }

    private Cart getCart(Long userId) {
        return cartRepository.findByUserId(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));
    }

    private Product getProduct(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PRODUCT_NOT_FOUND, productId.toString())));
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
            couponRepository.findByCodeIgnoreCase(cart.getAppliedCouponCode()).ifPresentOrElse(coupon -> {
                boolean expired = coupon.getExpiryDate() != null && coupon.getExpiryDate().isBefore(LocalDateTime.now());
                if (!coupon.isActive() || expired) {
                    cart.setAppliedCouponCode(null);
                    cart.setDiscountAmount(BigDecimal.ZERO);
                    return;
                }
                BigDecimal storeSubtotal = cart.getCartItems().stream()
                        .filter(item -> item.getProduct().getStore().getId().equals(coupon.getStore().getId()))
                        .map(item -> item.getProduct().getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal discount;
                if (coupon.getType() == CouponType.PERCENTAGE) {
                    discount = storeSubtotal.multiply(coupon.getDiscountValue())
                            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                } else {
                    discount = coupon.getDiscountValue().min(storeSubtotal);
                }
                cart.setDiscountAmount(discount);
            }, () -> {
                cart.setAppliedCouponCode(null);
                cart.setDiscountAmount(BigDecimal.ZERO);
            });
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

}
