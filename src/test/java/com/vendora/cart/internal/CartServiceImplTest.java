package com.vendora.cart.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.cart.dto.DtoCart;
import com.vendora.account.domain.User;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.domain.CartItem;
import com.vendora.catalog.domain.Product;
import com.vendora.store.domain.Store;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.coupon.ICouponService;
import com.vendora.catalog.IProductService;
import com.vendora.account.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CartServiceImplTest {

    @Mock CartRepository cartRepository;
    @Mock IProductService productService;
    @Mock IUserService userService;
    @Mock CartMapper cartMapper;
    @Mock ICouponService couponService;
    @Mock StringRedisTemplate redisTemplate;
    @Mock ObjectMapper objectMapper;
    @Mock ValueOperations<String, String> valueOps;

    @InjectMocks CartServiceImpl cartService;

    private User user;
    private Product product;
    private Cart cart;

    @BeforeEach
    void setUp() throws JsonProcessingException {
        user = new User();
        user.setId(1L);
        user.setEmail("test@example.com");

        product = new Product();
        product.setId(1L);
        product.setUnitPrice(new BigDecimal("50.00"));

        Store store = new Store();
        store.setId(1L);
        product.setStore(store);

        cart = new Cart();
        cart.setId(1L);
        cart.setUser(user);
        cart.setTotalPrice(BigDecimal.ZERO);
        cart.setCartItems(new ArrayList<>());

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
    }

    // ── addItemToCart ────────────────────────────────────────────────────────

    @Test
    void findEntityCartByUserIdForUpdate_reads_the_cart_with_a_row_lock() {
        when(cartRepository.findByUserIdForUpdate(user.getId())).thenReturn(Optional.of(cart));

        assertSame(cart, cartService.findEntityCartByUserIdForUpdate(user.getId()));
        verify(cartRepository, never()).findByUserId(any());
    }

    @Test
    void findEntityCartByUserIdForUpdate_creates_the_cart_when_the_user_has_none() {
        when(cartRepository.findByUserIdForUpdate(user.getId())).thenReturn(Optional.empty());
        when(userService.getUser(user.getId())).thenReturn(user);
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

        Cart created = cartService.findEntityCartByUserIdForUpdate(user.getId());

        assertSame(user, created.getUser());
        assertTrue(created.getCartItems().isEmpty());
    }

    @Test
    void addItem_adds_new_item_when_product_not_yet_in_cart() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(productService.getProduct(product.getId())).thenReturn(product);
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(cartMapper.toDto(any(Cart.class))).thenReturn(new DtoCart());

        var request = new com.vendora.cart.dto.DtoCartItemRequest();
        request.setProductId(product.getId());
        request.setQuantity(3);

        cartService.addItemToCart(user.getId(), request);

        assertEquals(1, cart.getCartItems().size());
        assertEquals(3, cart.getCartItems().get(0).getQuantity());
    }

    @Test
    void addItem_increases_quantity_when_same_product_already_in_cart() {
        CartItem existing = new CartItem();
        existing.setId(1L);
        existing.setProduct(product);
        existing.setQuantity(2);
        existing.setCart(cart);
        cart.getCartItems().add(existing);

        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(productService.getProduct(product.getId())).thenReturn(product);
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(cartMapper.toDto(any(Cart.class))).thenReturn(new DtoCart());

        var request = new com.vendora.cart.dto.DtoCartItemRequest();
        request.setProductId(product.getId());
        request.setQuantity(3);

        cartService.addItemToCart(user.getId(), request);

        assertEquals(1, cart.getCartItems().size());
        assertEquals(5, cart.getCartItems().get(0).getQuantity());
    }

    @Test
    void addItem_calculates_total_price_correctly() {
        Product product2 = new Product();
        product2.setId(2L);
        product2.setUnitPrice(new BigDecimal("30.00"));
        Store store = new Store();
        store.setId(1L);
        product2.setStore(store);

        CartItem existing = new CartItem();
        existing.setId(1L);
        existing.setProduct(product2);
        existing.setQuantity(1);
        existing.setCart(cart);
        cart.getCartItems().add(existing);

        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(productService.getProduct(product.getId())).thenReturn(product);
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(cartMapper.toDto(any(Cart.class))).thenReturn(new DtoCart());

        var request = new com.vendora.cart.dto.DtoCartItemRequest();
        request.setProductId(product.getId());
        request.setQuantity(2);

        cartService.addItemToCart(user.getId(), request);

        // product2: 1 * 30 = 30; product1: 2 * 50 = 100; total = 130
        assertEquals(new BigDecimal("130.00"), cart.getTotalPrice());
    }

    @Test
    void addItem_throws_when_cart_not_found_for_user() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.empty());

        var request = new com.vendora.cart.dto.DtoCartItemRequest();
        request.setProductId(product.getId());
        request.setQuantity(1);

        assertThrows(BaseException.class, () ->
                cartService.addItemToCart(user.getId(), request));
    }

    // ── removeItem ───────────────────────────────────────────────────────────

    @Test
    void removeItem_removes_correct_item_and_updates_total() {
        CartItem item1 = new CartItem();
        item1.setId(1L);
        item1.setProduct(product);
        item1.setQuantity(2);
        item1.setCart(cart);

        Product product2 = new Product();
        product2.setId(2L);
        product2.setUnitPrice(new BigDecimal("20.00"));
        Store store = new Store();
        store.setId(1L);
        product2.setStore(store);

        CartItem item2 = new CartItem();
        item2.setId(2L);
        item2.setProduct(product2);
        item2.setQuantity(1);
        item2.setCart(cart);

        cart.getCartItems().add(item1);
        cart.getCartItems().add(item2);

        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(cartMapper.toDto(any(Cart.class))).thenReturn(new DtoCart());

        cartService.removeItem(user.getId(), 1L);

        assertEquals(1, cart.getCartItems().size());
        assertEquals(2L, cart.getCartItems().get(0).getId());
        assertEquals(new BigDecimal("20.00"), cart.getTotalPrice());
    }

    // ── updateQuantity ───────────────────────────────────────────────────────

    @Test
    void updateQuantity_removes_item_when_quantity_is_zero_or_negative() {
        CartItem item = new CartItem();
        item.setId(1L);
        item.setProduct(product);
        item.setQuantity(3);
        item.setCart(cart);
        cart.getCartItems().add(item);

        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(cartMapper.toDto(any(Cart.class))).thenReturn(new DtoCart());

        cartService.updateQuantity(user.getId(), 1L, 0);

        assertTrue(cart.getCartItems().isEmpty());
    }

    @Test
    void updateQuantity_updates_item_quantity_correctly() {
        CartItem item = new CartItem();
        item.setId(1L);
        item.setProduct(product);
        item.setQuantity(3);
        item.setCart(cart);
        cart.getCartItems().add(item);

        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(cartMapper.toDto(any(Cart.class))).thenReturn(new DtoCart());

        cartService.updateQuantity(user.getId(), 1L, 5);

        assertEquals(5, item.getQuantity());
    }

    @Test
    void updateQuantity_throws_when_item_not_found_in_cart() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));

        assertThrows(BaseException.class, () ->
                cartService.updateQuantity(user.getId(), 999L, 2));
    }

    // ── clearCart ────────────────────────────────────────────────────────────

    @Test
    void clearCart_removes_all_items_and_invalidates_redis_cache() {
        CartItem item = new CartItem();
        item.setId(1L);
        item.setProduct(product);
        item.setQuantity(2);
        item.setCart(cart);
        cart.getCartItems().add(item);

        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

        cartService.clearCart(user.getId());

        assertTrue(cart.getCartItems().isEmpty());
        assertEquals(BigDecimal.ZERO, cart.getTotalPrice());
        assertNull(cart.getAppliedCouponCode());
        verify(redisTemplate).delete("cart:user:" + user.getId());
    }

    // ── Redis down: cache is optional, the database is the source of truth ──

    @Test
    void findCart_falls_back_to_database_when_redis_is_down() {
        DtoCart dto = new DtoCart();
        when(valueOps.get(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        doThrow(new RedisConnectionFailureException("down"))
                .when(valueOps).set(anyString(), anyString(), any(Duration.class));
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(cartMapper.toDto(cart)).thenReturn(dto);

        assertSame(dto, cartService.findCartByUserId(user.getId()));
    }

    @Test
    void clearCart_succeeds_when_redis_is_down() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(redisTemplate.delete(anyString())).thenThrow(new RedisConnectionFailureException("down"));

        assertDoesNotThrow(() -> cartService.clearCart(user.getId()));
        verify(cartRepository).save(cart);
    }

    // ── findEntityCartByUserId ───────────────────────────────────────────────

    @Test
    void findEntityCartByUserId_creates_new_cart_when_user_has_no_cart() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(userService.getUser(user.getId())).thenReturn(user);
        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

        Cart result = cartService.findEntityCartByUserId(user.getId());

        assertNotNull(result);
        assertEquals(user, result.getUser());
        assertEquals(BigDecimal.ZERO, result.getTotalPrice());
        verify(cartRepository).save(any(Cart.class));
    }

    @Test
    void findEntityCartByUserId_returns_existing_cart_when_found() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));

        Cart result = cartService.findEntityCartByUserId(user.getId());

        assertSame(cart, result);
        verify(cartRepository, never()).save(any());
    }

    @Test
    void findEntityCartByUserId_throws_when_user_not_found_and_no_cart() {
        when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(userService.getUser(user.getId()))
                .thenThrow(new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, user.getId().toString())));

        assertThrows(BaseException.class, () ->
                cartService.findEntityCartByUserId(user.getId()));
    }

    // ── removeCouponFromCart ─────────────────────────────────────────────────

    @Test
    void removeCoupon_succeeds_when_redis_is_down() throws JsonProcessingException {
        DtoCart dto = new DtoCart();
        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));
        when(cartRepository.save(cart)).thenReturn(cart);
        when(cartMapper.toDto(cart)).thenReturn(dto);
        doThrow(new RedisConnectionFailureException("down"))
                .when(valueOps).set(anyString(), anyString(), any(Duration.class));

        assertSame(dto, cartService.removeCouponFromCart(1L));
    }
}
