package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoOrderItem extends BaseDto {
    private Long productId;
    private String productName;
    private String productImageUrl;
    private int quantity;
    private BigDecimal price;
}
