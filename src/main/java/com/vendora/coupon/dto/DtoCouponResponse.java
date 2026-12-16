package com.vendora.coupon.dto;

import com.vendora.shared.BaseDto;
import com.vendora.coupon.domain.CouponStatus;
import com.vendora.coupon.domain.CouponType;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoCouponResponse extends BaseDto {
    private String code;
    private CouponType type;
    private BigDecimal discountValue;
    private BigDecimal minOrderAmount;
    private LocalDateTime expiryDate;
    private Integer usageLimit;
    private int usageCount;
    private boolean active;
    private CouponStatus status;
    private Long storeId;
    private String storeName;
}
