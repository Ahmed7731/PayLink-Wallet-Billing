package com.paylink.common.events;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** A payment became Failed. The reason is written for the customer. */
public record PaymentFailed(UUID paymentId, String reference, UUID accountId, Money billAmount,
                            Money totalAmount, String reason,
                            Instant occurredAt) implements DomainEvent {
}
