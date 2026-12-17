package com.paylink.reconciliation.domain;

import java.time.Instant;
import java.time.LocalDate;

/** A biller settlement file for one business date (FR-26). */
public record SettlementFile(
        long id,
        long billerId,
        LocalDate businessDate,
        String fileName,
        Instant receivedAt,
        Instant reconciledAt
) {
}