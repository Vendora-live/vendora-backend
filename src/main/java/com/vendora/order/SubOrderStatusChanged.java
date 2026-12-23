package com.vendora.order;

import com.vendora.order.domain.OrderStatus;
import com.vendora.shared.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/** Shipping moved a sub-order. Payment, cancellation and refunds have their own events. */
public record SubOrderStatusChanged(UUID eventId, Instant occurredAt, Long subOrderId, Long masterOrderId,
                                    OrderStatus from, OrderStatus to) implements DomainEvent {

    public static SubOrderStatusChanged of(Long subOrderId, Long masterOrderId, OrderStatus from, OrderStatus to) {
        return new SubOrderStatusChanged(UUID.randomUUID(), Instant.now(), subOrderId, masterOrderId, from, to);
    }
}
