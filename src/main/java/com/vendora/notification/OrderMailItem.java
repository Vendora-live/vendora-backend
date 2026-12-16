package com.vendora.notification;

import java.math.BigDecimal;

/**
 * One order line for an e-mail. Mails are sent @Async on another thread, so they must get
 * plain values: a JPA entity would lazy-load through the caller's Hibernate session from
 * that thread, and a session is not thread-safe.
 */
public record OrderMailItem(String productName, int quantity, BigDecimal unitPrice) {
}
