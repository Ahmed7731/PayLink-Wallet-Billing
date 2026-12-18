package com.paylink.reconciliation.api;

import java.time.Instant;
import java.time.LocalDate;

/** One stored settlement file of a biller for a business date. */
public record SettlementFileView(
        long id,
        long billerId,
        LocalDate businessDate,
        String fileName,
        Instant receivedAt,
        int recordCount
) {
}