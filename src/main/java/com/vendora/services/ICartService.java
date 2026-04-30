package com.vendora.services;

import com.vendora.dto.request.DtoCartItemRequest;
import com.vendora.dto.response.DtoCart;
import com.vendora.entities.Cart;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface ICartService {


    DtoCart findCartByUserId(Long userId);

    DtoCart addItemToCart(Long userId, DtoCartItemRequest itemRequest);

    DtoCart updateQuantity(Long userId, Long itemId, int quantity);

    DtoCart removeItem(Long userId, Long itemId);

    void clearCart(Long userId);

    RestPageableEntity<DtoCart> findAllCarts(RestPageableRequest request);

    void adminDeleteCart(Long cartId);

    Cart findEntityCartByUserId(Long userId);
}
