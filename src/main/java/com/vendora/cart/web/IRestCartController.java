package com.vendora.cart.web;

import com.vendora.cart.dto.DtoCartItemRequest;
import com.vendora.cart.dto.DtoCart;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
