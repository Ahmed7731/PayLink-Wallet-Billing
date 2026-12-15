package com.paylink.common.events;

import java.time.Instant;
import java.util.UUID;

/** The biller did not answer in time. The money stays held. */
public record PaymentUnknown(UUID paymentId, String reference, UUID accountId,
                             Instant occurredAt) implements DomainEvent {
}
