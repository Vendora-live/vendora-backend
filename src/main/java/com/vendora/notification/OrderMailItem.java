package com.vendora.notification;

import com.vendora.order.domain.OrderItem;

import java.math.BigDecimal;

/**
 * One order line for an e-mail. Mails are sent @Async on another thread, so they must get
 * plain values: a JPA entity would lazy-load through the caller's Hibernate session from
 * that thread, and a session is not thread-safe.
 */
public record OrderMailItem(String productName, int quantity, BigDecimal unitPrice) {

    /** Call inside the caller's transaction (reads the product name). */
    public static OrderMailItem from(OrderItem item) {
        return new OrderMailItem(item.getProduct().getName(), item.getQuantity(), item.getPrice());
    }
}
