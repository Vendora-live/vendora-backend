package com.vendora.catalog.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoProduct extends BaseDto {
    private String name;
    private String description;
    private String primaryImageUrl;
    private List<DtoProductImage> images;
    private String sku;
    private BigDecimal unitPrice;
    private Integer stockQuantity;
    private Long storeId;
    private String categoryName;
    /** Null when there are no reviews. */
    private Double averageRating;
    private long reviewCount;
}
