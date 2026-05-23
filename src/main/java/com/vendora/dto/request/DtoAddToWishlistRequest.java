package com.vendora.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DtoAddToWishlistRequest {

    @NotNull(message = "Product ID can't be null")
    private Long productId;
}
