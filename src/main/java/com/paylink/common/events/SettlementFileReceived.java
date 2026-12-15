package com.paylink.common.events;

import java.time.Instant;
import java.time.LocalDate;

/** A biller's settlement file arrived. Reconciliation compares it with our payments. */
public record SettlementFileReceived(long settlementFileId, long billerId, LocalDate businessDate,
                                     Instant occurredAt) implements DomainEvent {
}
