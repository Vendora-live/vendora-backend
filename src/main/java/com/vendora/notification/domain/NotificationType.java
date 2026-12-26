package com.vendora.notification.domain;

/** Clients know the icon, title and target page of each type; a new one also needs notifications_type_check. */
public enum NotificationType {
    /** orderId is the seller's sub-order. In all others it is the master order, the number the buyer knows. */
    NEW_ORDER,
    ORDER_SHIPPED,
    ORDER_DELIVERED,
    REFUND_APPROVED,
    REFUND_REJECTED,
    /** data: amount */
    EXTRA_PAYMENT_REFUNDED,
    /** data: productName, imageUrl, oldPrice, newPrice */
    FAVORITE_PRICE_DROPPED
}
