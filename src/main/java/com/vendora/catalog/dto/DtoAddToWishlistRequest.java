package com.vendora.catalog.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DtoAddToWishlistRequest {

    @NotNull(message = "Product ID can't be null")
    private Long productId;
}
