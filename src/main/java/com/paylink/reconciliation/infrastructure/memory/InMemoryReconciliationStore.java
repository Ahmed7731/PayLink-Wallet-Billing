package com.paylink.reconciliation.infrastructure.memory;

import com.paylink.payment.api.PaymentView;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.application.ReconciliationStore;
import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.SettlementFile;
import com.paylink.reconciliation.domain.SettlementRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** In-memory store for Reconciliation tests; no database needed. */
public class InMemoryReconciliationStore implements ReconciliationStore {

    private final AtomicLong fileIds = new AtomicLong(0);
    private final AtomicLong recordIds = new AtomicLong(0);
    private final AtomicLong differenceIds = new AtomicLong(0);

    private final Map<Long, SettlementFile> files = new HashMap<>();
    private final Map<Long, List<SettlementRecord>> recordsByFile = new HashMap<>();
    private final List<ReconciliationDifference> differences = new ArrayList<>();
    private List<PaymentView> payments = new ArrayList<>();

    public void setPayments(List<PaymentView> payments) {
        this.payments = List.copyOf(payments);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return work.get();
    }

    @Override
    public SettlementFile insertFile(SettlementFile file) {
        long id = fileIds.incrementAndGet();
        SettlementFile saved = new SettlementFile(id, file.billerId(), file.businessDate(),
                file.fileName(), file.receivedAt(), null);
        files.put(id, saved);
        recordsByFile.put(id, new ArrayList<>());
        return saved;
    }

    @Override
    public void insertRecords(List<SettlementRecord> records) {
        for (SettlementRecord r : records) {
            long id = recordIds.incrementAndGet();
            SettlementRecord saved = new SettlementRecord(id, r.settlementFileId(), r.billerReference(),
                    r.amount(), r.status());
            recordsByFile.computeIfAbsent(saved.settlementFileId(), k -> new ArrayList<>()).add(saved);
        }
    }

    @Override
    public Optional<SettlementFile> findFile(long settlementFileId) {
        return Optional.ofNullable(files.get(settlementFileId));
    }

    @Override
    public Optional<SettlementFile> findFileByBillerDateName(long billerId, LocalDate businessDate,
                                                             String fileName) {
        return files.values().stream()
                .filter(f -> f.billerId() == billerId
                        && f.businessDate().equals(businessDate)
                        && f.fileName().equals(fileName))
                .findFirst();
    }

    @Override
    public SettlementFile markReconciled(long settlementFileId, Instant at) {
        SettlementFile existing = files.get(settlementFileId);
        if (existing == null) {
            throw new IllegalStateException("Settlement file not found: " + settlementFileId);
        }
        SettlementFile updated = new SettlementFile(existing.id(), existing.billerId(),
                existing.businessDate(), existing.fileName(), existing.receivedAt(), at);
        files.put(settlementFileId, updated);
        return updated;
    }

    @Override
    public List<SettlementRecord> recordsOf(long settlementFileId) {
        return List.copyOf(recordsByFile.getOrDefault(settlementFileId, List.of()));
    }

    @Override
    public List<ReconciliationDifference> differencesOfFile(long settlementFileId) {
        return differences.stream()
                .filter(d -> d.settlementFileId() == settlementFileId)
                .toList();
    }

    @Override
    public List<ReconciliationDifference> findDifferences(ReviewStatus status) {
        if (status == null) {
            return List.copyOf(differences);
        }
        return differences.stream()
                .filter(d -> d.reviewStatus() == status)
                .toList();
    }

    @Override
    public Optional<ReconciliationDifference> findDifference(long differenceId) {
        return differences.stream().filter(d -> d.id() == differenceId).findFirst();
    }

    @Override
    public ReconciliationDifference insertDifference(ReconciliationDifference d) {
        long id = differenceIds.incrementAndGet();
        ReconciliationDifference saved = new ReconciliationDifference(id, d.settlementFileId(),
                d.settlementRecordId(), d.paymentId(), d.billerReference(), d.paylinkAmount(),
                d.billerAmount(), d.differenceType(), d.reviewStatus(), d.reviewedBy(), d.createdAt());
        differences.add(saved);
        return saved;
    }

    @Override
    public ReconciliationDifference updateDifferenceReview(long differenceId, ReviewStatus status,
                                                           Long staffUserId, Instant decidedAt) {
        for (int i = 0; i < differences.size(); i++) {
            ReconciliationDifference d = differences.get(i);
            if (d.id() == differenceId) {
                ReconciliationDifference updated = new ReconciliationDifference(
                        d.id(), d.settlementFileId(), d.settlementRecordId(), d.paymentId(),
                        d.billerReference(), d.paylinkAmount(), d.billerAmount(), d.differenceType(),
                        status, staffUserId, d.createdAt());
                differences.set(i, updated);
                return updated;
            }
        }
        throw new IllegalStateException("Difference not found: " + differenceId);
    }

    @Override
    public List<PaymentView> findPaymentsForBillerOnDate(long billerId, LocalDate businessDate) {
        return List.copyOf(payments);
    }
}