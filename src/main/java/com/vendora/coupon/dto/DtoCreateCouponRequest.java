package com.vendora.coupon.dto;

import com.vendora.coupon.domain.CouponType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class DtoCreateCouponRequest {

    @NotBlank(message = "Coupon code cannot be blank.")
    private String code;

    @NotNull(message = "Coupon type cannot be null.")
    private CouponType type;

    @NotNull(message = "Discount value cannot be null.")
    @DecimalMin(value = "0.01", message = "Discount value must be greater than 0.")
    private BigDecimal discountValue;

    private BigDecimal minOrderAmount;

    private LocalDateTime expiryDate;

    private Integer usageLimit;
}
