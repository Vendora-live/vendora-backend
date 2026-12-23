package com.vendora.shared;

import java.time.Instant;
import java.util.UUID;

/**
 * Something that has happened. Published inside the transaction that made it happen and handled after commit;
 * until then it lives in the event_publication table, so it carries ids only, never personal data.
 */
public interface DomainEvent {

    /** Same value on every retry: listeners build their "only once" keys from it. */
    UUID eventId();

    Instant occurredAt();
}
