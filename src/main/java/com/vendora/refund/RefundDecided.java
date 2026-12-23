package com.vendora.refund;

import com.vendora.refund.domain.RefundRequestStatus;
import com.vendora.shared.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** The seller's decision: result is REFUNDED or REJECTED. */
public record RefundDecided(UUID eventId, Instant occurredAt, Long refundId, RefundRequestStatus result)
        implements DomainEvent {

    public static RefundDecided of(Long refundId, RefundRequestStatus result) {
        return new RefundDecided(UUID.randomUUID(), Instant.now(), refundId, result);
    }
}
