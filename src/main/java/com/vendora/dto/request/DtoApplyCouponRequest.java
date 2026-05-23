package com.vendora.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DtoApplyCouponRequest {

    @NotBlank(message = "Coupon code cannot be blank.")
    private String code;
}
