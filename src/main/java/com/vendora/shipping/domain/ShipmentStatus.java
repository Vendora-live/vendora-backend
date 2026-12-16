package com.vendora.shipping.domain;

public enum ShipmentStatus {
    PENDING,
    LABEL_CREATED,
    IN_TRANSIT,
    OUT_FOR_DELIVERY,
    DELIVERED,
    RETURNED,
    CANCELLED
}
