package com.vendora.order;

import com.vendora.shared.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record OrderPaid(UUID eventId, Instant occurredAt, Long masterOrderId) implements DomainEvent {

    public static OrderPaid of(Long masterOrderId) {
        return new OrderPaid(UUID.randomUUID(), Instant.now(), masterOrderId);
    }
}
