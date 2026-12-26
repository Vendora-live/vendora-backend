package com.vendora.payment;

import com.vendora.payment.domain.PaymentProvider;
import com.vendora.shared.DomainEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Money arrived that no order is waiting for: the order is cancelled or already paid. It goes back. */
public record UnexpectedPaymentReceived(UUID eventId, Instant occurredAt, Long masterOrderId, PaymentProvider provider,
                                        String chargeRef, BigDecimal amount) implements DomainEvent {

    public static UnexpectedPaymentReceived of(Long masterOrderId, PaidInfo paid) {
        return new UnexpectedPaymentReceived(UUID.randomUUID(), Instant.now(), masterOrderId, paid.provider(),
                paid.paymentIntentId(), paid.amount());
    }
}
