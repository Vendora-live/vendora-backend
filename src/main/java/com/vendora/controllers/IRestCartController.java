package com.vendora.controllers;

import com.vendora.dto.request.DtoCartItemRequest;
import com.vendora.dto.response.DtoCart;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestCartController {

    RootEntity<DtoCart> findCartByUserId(UserDetails userDetails);

    RootEntity<DtoCart> addItemToCart(UserDetails userDetails, DtoCartItemRequest itemRequest);

    RootEntity<DtoCart> updateQuantity(UserDetails userDetails, Long itemId, int quantity);

    RootEntity<DtoCart> removeItem(UserDetails userDetails, Long itemId);

    RootEntity<Void> clearCart(UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoCart>> findAllCarts(RestPageableRequest request);

    RootEntity<DtoCart> findCartByUserId(Long userId);

    RootEntity<Void> adminDeleteCart(Long cartId);
}
