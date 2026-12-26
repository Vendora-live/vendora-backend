package com.vendora.payment;

import com.vendora.shared.DomainEvent;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/** Money no order was waiting for is on its way back to the buyer: the provider accepted the refund. */
public record ExtraPaymentRefunded(UUID eventId, Instant occurredAt, Long masterOrderId, BigDecimal amount)
        implements DomainEvent {

    /** The id comes from the charge: a payment reported twice is refunded once, so the buyer hears about it once. */
    public static ExtraPaymentRefunded of(UnexpectedPaymentReceived payment) {
        UUID id = UUID.nameUUIDFromBytes(("extra-payment:" + payment.provider() + ":" + payment.chargeRef())
                .getBytes(StandardCharsets.UTF_8));
        return new ExtraPaymentRefunded(id, Instant.now(), payment.masterOrderId(), payment.amount());
    }
}
