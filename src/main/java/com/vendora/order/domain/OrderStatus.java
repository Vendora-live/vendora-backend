package com.vendora.order.domain;

public enum OrderStatus {
    PENDING,
    PAID,
    PARTIALLY_SHIPPED,
    SHIPPED,
    PARTIALLY_DELIVERED,
    DELIVERED,
    PARTIALLY_REFUNDED,
    REFUNDED,
    CANCELLED
}
