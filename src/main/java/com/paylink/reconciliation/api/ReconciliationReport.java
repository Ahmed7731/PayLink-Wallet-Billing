package com.paylink.reconciliation.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Result of reconciling one settlement file against PayLink's records (FR-26). */
public record ReconciliationReport(
        long settlementFileId,
        long billerId,
        LocalDate businessDate,
        int totalRecords,
        int matchedCount,
        List<ReconciliationDifferenceView> differences,
        Instant generatedAt
) {
    public ReconciliationReport {
        differences = differences == null ? List.of() : List.copyOf(differences);
    }
}