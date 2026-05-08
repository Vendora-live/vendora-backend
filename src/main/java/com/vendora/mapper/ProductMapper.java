package com.vendora.mapper;

import com.vendora.dto.response.DtoProduct;
import com.vendora.dto.response.DtoProductImage;
import com.vendora.entities.Product;
import com.vendora.entities.ProductImage;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ProductMapper {

    public DtoProductImage toImageDto(ProductImage image) {
        DtoProductImage dto = new DtoProductImage();
        dto.setId(image.getId());
        dto.setImageUrl(image.getImageUrl());
        dto.setDisplayOrder(image.getDisplayOrder());
        dto.setPrimary(image.isPrimary());
        return dto;
    }

    public DtoProduct toDto(Product product) {
        DtoProduct dto = new DtoProduct();
        BeanUtils.copyProperties(product, dto);

        if (product.getStore() != null) dto.setStoreId(product.getStore().getId());
        if (product.getCategory() != null) dto.setCategoryName(product.getCategory().getName());

        List<DtoProductImage> imageDtos = product.getImages().stream()
                .map(this::toImageDto)
                .toList();
        dto.setImages(imageDtos);
        dto.setPrimaryImageUrl(
                imageDtos.stream()
                        .filter(DtoProductImage::isPrimary)
                        .map(DtoProductImage::getImageUrl)
                        .findFirst()
                        .orElse(imageDtos.isEmpty() ? null : imageDtos.get(0).getImageUrl())
        );

        return dto;
    }

    public String getPrimaryImageUrl(Product product) {
        return product.getImages().stream()
                .filter(ProductImage::isPrimary)
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(product.getImages().isEmpty() ? null : product.getImages().get(0).getImageUrl());
    }
}
