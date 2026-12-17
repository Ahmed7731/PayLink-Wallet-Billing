package com.paylink.reconciliation.api;

import java.util.List;

/**
 * Public interface of the Reconciliation module (FR-26).
 *
 * A settlement file is stored first and announced with SettlementFileReceived; the broker delivers it to
 * reconciliation, which compares every line with PayLink's payments for the same biller and business date.
 * Only an Unknown payment that the closed settlement file proves paid or not paid changes state; every other
 * difference is flagged for support and moves no money (A-33, A-38, hard case 7).
 */
public interface ReconciliationService {

    /** Stores the file and its records, then publishes SettlementFileReceived. */
    SettlementFileView ingest(IngestSettlementFileCommand command);

    /** Runs the comparison for a stored settlement file. Safe to run twice for the same file. */
    ReconciliationReport reconcile(long settlementFileId);

    /** Returns the last report for a stored settlement file, or throws 404 when not reconciled yet. */
    ReconciliationReport getReport(long settlementFileId);

    /** Support view: differences filtered by review status (null means all). */
    List<ReconciliationDifferenceView> listDifferences(ReviewStatus status);

    /** Support marks a difference as reviewed or dismissed. */
    ReconciliationDifferenceView decideDifference(long differenceId, ReviewStatus decision,
                                                  Long staffUserId, String reason, String actor);
}