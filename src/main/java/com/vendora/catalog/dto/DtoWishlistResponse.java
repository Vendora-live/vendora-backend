package com.vendora.catalog.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoWishlistResponse extends BaseDto {

    private Long productId;
    private String productName;
    private String primaryImageUrl;
    private BigDecimal unitPrice;
    private String categoryName;
    private Long storeId;
    private String storeName;
    private Integer stockQuantity;
}
