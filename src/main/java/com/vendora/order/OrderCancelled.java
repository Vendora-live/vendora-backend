package com.vendora.order;

import com.vendora.shared.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record OrderCancelled(UUID eventId, Instant occurredAt, Long masterOrderId, CancelReason reason)
        implements DomainEvent {

    public static OrderCancelled of(Long masterOrderId, CancelReason reason) {
        return new OrderCancelled(UUID.randomUUID(), Instant.now(), masterOrderId, reason);
    }
}
