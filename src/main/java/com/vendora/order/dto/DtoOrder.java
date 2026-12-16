package com.vendora.order.dto;

import com.vendora.shared.BaseDto;
import com.vendora.order.domain.OrderStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoOrder extends BaseDto {

    private OrderStatus status;
    private BigDecimal grandTotal;
    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private String appliedCouponCode;
    private LocalDateTime orderDate;
    private Long storeId;
    private String storeName;
    private Long parentOrderId;
    private LocalDateTime deliveredAt;
    private List<DtoOrderItem> items;
    private List<DtoOrder> subOrders;
    private String fullAddress;
    private String customerName;
}
