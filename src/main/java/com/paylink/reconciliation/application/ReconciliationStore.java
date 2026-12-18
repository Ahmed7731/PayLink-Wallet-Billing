package com.paylink.reconciliation.application;

import com.paylink.payment.api.PaymentView;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.SettlementFile;
import com.paylink.reconciliation.domain.SettlementRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Storage needed by the Reconciliation module (tables settlement_file, settlement_record,
 * reconciliation_difference).
 */
public interface ReconciliationStore {

    /** Runs the work in one database transaction, so differences, payment changes and reconciled_at commit together. */
    <T> T inTransaction(Supplier<T> work);

    SettlementFile insertFile(SettlementFile file);

    void insertRecords(List<SettlementRecord> records);

    Optional<SettlementFile> findFile(long settlementFileId);

    /** Finds an existing file for the same biller, business date and file name (ingestion idempotency). */
    Optional<SettlementFile> findFileByBillerDateName(long billerId, LocalDate businessDate, String fileName);

    SettlementFile markReconciled(long settlementFileId, Instant at);

    List<SettlementRecord> recordsOf(long settlementFileId);

    List<ReconciliationDifference> differencesOfFile(long settlementFileId);

    List<ReconciliationDifference> findDifferences(ReviewStatus status);

    Optional<ReconciliationDifference> findDifference(long differenceId);

    ReconciliationDifference insertDifference(ReconciliationDifference difference);

    ReconciliationDifference updateDifferenceReview(long differenceId, ReviewStatus status,
                                                    Long staffUserId, Instant decidedAt);

    /** Read-only list of payments of one biller on one business date for the comparison (FR-26). */
    List<PaymentView> findPaymentsForBillerOnDate(long billerId, LocalDate businessDate);
}