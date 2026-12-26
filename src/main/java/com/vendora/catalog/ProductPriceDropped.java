package com.vendora.catalog;

import com.vendora.shared.DomainEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A product in stock became noticeably cheaper. Name and image as they were at that moment. */
public record ProductPriceDropped(UUID eventId, Instant occurredAt, Long productId, String productName, String imageUrl,
                                  BigDecimal oldPrice, BigDecimal newPrice) implements DomainEvent {

    public static ProductPriceDropped of(Long productId, String productName, String imageUrl,
                                         BigDecimal oldPrice, BigDecimal newPrice) {
        return new ProductPriceDropped(UUID.randomUUID(), Instant.now(), productId, productName, imageUrl, oldPrice, newPrice);
    }
}
