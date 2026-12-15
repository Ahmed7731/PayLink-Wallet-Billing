package com.paylink.common.events;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** A failed payment was refunded: the hold was released to the wallet. */
public record PaymentRefunded(UUID paymentId, String reference, UUID accountId, Money amount,
                              Instant occurredAt) implements DomainEvent {
}
