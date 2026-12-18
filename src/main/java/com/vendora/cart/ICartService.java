package com.vendora.cart;

import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.cart.dto.DtoCart;
import com.vendora.cart.domain.Cart;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface ICartService {


    DtoCart findCartByUserId(Long userId);

    DtoCart addItemToCart(Long userId, DtoCartItemRequest itemRequest);

    DtoCart updateQuantity(Long userId, Long itemId, int quantity);

    DtoCart removeItem(Long userId, Long itemId);

    void clearCart(Long userId);

    RestPageableEntity<DtoCart> findAllCarts(RestPageableRequest request);

    void adminDeleteCart(Long cartId);

    Cart findEntityCartByUserId(Long userId);

    /** Same cart with a row lock (until the transaction ends); callers must be in a transaction. Never cached. */
    Cart findEntityCartByUserIdForUpdate(Long userId);

    DtoCart applyCouponToCart(Long userId, String code);

    DtoCart removeCouponFromCart(Long userId);

    void deleteForUser(Long userId);
}
