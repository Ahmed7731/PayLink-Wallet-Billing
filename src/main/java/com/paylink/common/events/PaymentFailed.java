package com.paylink.common.events;

import java.time.Instant;
import java.util.UUID;

/** A payment became Failed. The reason is written for the customer. */
public record PaymentFailed(UUID paymentId, String reference, UUID accountId, String reason,
                            Instant occurredAt) implements DomainEvent {
}
