package com.vendora.mapper;

import com.vendora.dto.response.DtoWishlistResponse;
import com.vendora.entities.Product;
import com.vendora.entities.ProductImage;
import com.vendora.entities.Wishlist;
import org.springframework.stereotype.Component;

@Component
public class WishlistMapper {

    public DtoWishlistResponse toDto(Wishlist wishlist) {
        if (wishlist == null) return null;

        Product product = wishlist.getProduct();

        DtoWishlistResponse dto = new DtoWishlistResponse();
        dto.setId(wishlist.getId());
        dto.setCreatedAt(wishlist.getCreatedAt());
        dto.setUpdatedAt(wishlist.getUpdatedAt());

        dto.setProductId(product.getId());
        dto.setProductName(product.getName());
        dto.setUnitPrice(product.getUnitPrice());
        dto.setStockQuantity(product.getStockQuantity());

        String primaryUrl = product.getImages().stream()
                .filter(ProductImage::isPrimary)
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(product.getImages().isEmpty() ? null : product.getImages().get(0).getImageUrl());
        dto.setPrimaryImageUrl(primaryUrl);

        if (product.getCategory() != null) {
            dto.setCategoryName(product.getCategory().getName());
        }

        if (product.getStore() != null) {
            dto.setStoreId(product.getStore().getId());
            dto.setStoreName(product.getStore().getName());
        }

        return dto;
    }
}
