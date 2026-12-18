package com.paylink.common.events;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** A payment reached the final state Completed. Notifications send the receipt. */
public record PaymentCompleted(UUID paymentId, String reference, UUID accountId, Money billAmount, Money totalAmount,
                               String billerCode, Instant occurredAt) implements DomainEvent {
}
