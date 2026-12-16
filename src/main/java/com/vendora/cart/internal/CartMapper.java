package com.vendora.cart.internal;

import com.vendora.cart.dto.DtoCart;
import com.vendora.cart.dto.DtoCartItem;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.domain.CartItem;
import com.vendora.catalog.internal.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class CartMapper {

    private final ProductMapper productMapper;

    public DtoCart toDto(Cart cart) {
        DtoCart dto = new DtoCart();
        BeanUtils.copyProperties(cart, dto);
        dto.setUserId(cart.getUser().getId());

        int totalItems = 0;
        for (CartItem item : cart.getCartItems()) {
            dto.getItems().add(toItemDto(item));
            totalItems += item.getQuantity();
        }
        dto.setTotalItems(totalItems);

        BigDecimal discount = cart.getDiscountAmount() != null ? cart.getDiscountAmount() : BigDecimal.ZERO;
        dto.setDiscountAmount(discount);
        dto.setFinalTotal(cart.getTotalPrice().subtract(discount).max(BigDecimal.ZERO));
        return dto;
    }

    public DtoCartItem toItemDto(CartItem cartItem) {
        DtoCartItem dto = new DtoCartItem();
        BeanUtils.copyProperties(cartItem, dto);
        dto.setProductId(cartItem.getProduct().getId());
        dto.setProductName(cartItem.getProduct().getName());
        dto.setProductPrice(cartItem.getProduct().getUnitPrice());
        dto.setProductImageUrl(productMapper.getPrimaryImageUrl(cartItem.getProduct()));
        dto.setTotalLinePrice(cartItem.getProduct().getUnitPrice()
                .multiply(BigDecimal.valueOf(cartItem.getQuantity())));
        return dto;
    }
}
