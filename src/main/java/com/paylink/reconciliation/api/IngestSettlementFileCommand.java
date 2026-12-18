package com.paylink.reconciliation.api;

import java.time.LocalDate;
import java.util.List;

/** Stores a biller settlement file and its lines, then announces SettlementFileReceived. */
public record IngestSettlementFileCommand(
        long billerId,
        LocalDate businessDate,
        String fileName,
        List<SettlementRecordInput> records
) {
    public IngestSettlementFileCommand {
        if (billerId <= 0) {
            throw new IllegalArgumentException("billerId is required");
        }
        if (businessDate == null) {
            throw new IllegalArgumentException("businessDate is required");
        }
        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException("fileName is required");
        }
        records = records == null ? List.of() : List.copyOf(records);
    }
}