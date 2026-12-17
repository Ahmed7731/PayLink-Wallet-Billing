package com.paylink.reconciliation.application;

import com.paylink.common.ApiException;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.events.EventPublisher;
import com.paylink.common.events.SettlementFileReceived;
import com.paylink.payment.api.BillerCallbackCommand;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.reconciliation.api.DifferenceType;
import com.paylink.reconciliation.api.IngestSettlementFileCommand;
import com.paylink.reconciliation.api.ReconciliationDifferenceView;
import com.paylink.reconciliation.api.ReconciliationReport;
import com.paylink.reconciliation.api.ReconciliationService;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.SettlementFile;
import com.paylink.reconciliation.domain.SettlementRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
/**
 * Compares a biller settlement file with PayLink payments (FR-26, A-33, A-38, hard case 7).
 * Only Unknown/SentToBiller payments whose outcome is proven by a closed settlement file change state;
 * every other difference is flagged for support and moves no money.
 */
public class ReconciliationServiceImpl implements ReconciliationService {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private final ReconciliationStore store;
    private final PaymentService paymentService;
    private final EventPublisher events;
    private final AuditRecorder audit;
    private final Clock clock;

    public ReconciliationServiceImpl(
            ReconciliationStore store,
            PaymentService paymentService,
            EventPublisher events,
            AuditRecorder audit,
            Clock clock) {
        this.store = store;
        this.paymentService = paymentService;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public SettlementFileView ingest(IngestSettlementFileCommand command) {
        return store.inTransaction(() -> ingestInsideTransaction(command));
    }

    private SettlementFileView ingestInsideTransaction(IngestSettlementFileCommand command) {
        Optional<SettlementFile> existing = store.findFileByBillerDateName(
                command.billerId(), command.businessDate(), command.fileName());
        if (existing.isPresent()) {
            throw ApiException.conflict("SETTLEMENT_FILE_ALREADY_RECEIVED",
                    "Settlement file " + command.fileName() + " for biller " + command.billerId()
                            + " on " + command.businessDate() + " was already received");
        }
        Instant now = clock.instant();
        SettlementFile savedFile;
        try {
            savedFile = store.insertFile(new SettlementFile(
                    0, command.billerId(), command.businessDate(), command.fileName(), now, null));
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("SETTLEMENT_FILE_ALREADY_RECEIVED",
                    "Settlement file " + command.fileName() + " for biller " + command.billerId()
                            + " on " + command.businessDate() + " was already received");
        }

        List<SettlementRecord> records = new ArrayList<>();
        for (SettlementRecordInput input : command.records()) {
            records.add(new SettlementRecord(0, savedFile.id(), input.billerReference(),
                    input.amount(), input.status()));
        }
        store.insertRecords(records);

        events.publish(new SettlementFileReceived(
                savedFile.id(), savedFile.billerId(), savedFile.businessDate(), now));

        return new SettlementFileView(savedFile.id(), savedFile.billerId(), savedFile.businessDate(),
                savedFile.fileName(), savedFile.receivedAt(), records.size());
    }


    @Override
    public ReconciliationReport reconcile(long settlementFileId) {
        return store.inTransaction(() -> reconcileInsideTransaction(settlementFileId));
    }

    private ReconciliationReport reconcileInsideTransaction(long settlementFileId) {
        SettlementFile file = store.findFile(settlementFileId).orElseThrow(
                () -> ApiException.notFound("SETTLEMENT_FILE_NOT_FOUND",
                        "Settlement file " + settlementFileId + " does not exist"));
        List<SettlementRecord> records = store.recordsOf(settlementFileId);

        if (file.reconciledAt() != null) {
            return buildReport(file, records, store.differencesOfFile(settlementFileId));
        }

        List<PaymentView> payments = store.findPaymentsForBillerOnDate(
                file.billerId(), file.businessDate());
        Map<String, PaymentView> byBillerReference = new LinkedHashMap<>();
        for (PaymentView payment : payments) {
            if (payment.billerReference() != null && !payment.billerReference().isBlank()) {
                byBillerReference.put(payment.billerReference(), payment);
            }
        }

        Set<String> processedReferences = new HashSet<>();
        Set<UUID> seenPayments = new HashSet<>();
        List<ReconciliationDifference> newDifferences = new ArrayList<>();

        for (SettlementRecord record : records) {
            if (!processedReferences.add(record.billerReference())) {
                PaymentView duplicatePayment = byBillerReference.get(record.billerReference());
                newDifferences.add(new ReconciliationDifference(
                        0, file.id(), record.id(),
                        duplicatePayment == null ? null : duplicatePayment.id(),
                        record.billerReference(),
                        duplicatePayment == null ? null : duplicatePayment.billAmount(),
                        record.amount(),
                        DifferenceType.DUPLICATE_SETTLEMENT_LINE,
                        ReviewStatus.OPEN, null, clock.instant()));
                continue;
            }
            PaymentView payment = byBillerReference.get(record.billerReference());
            if (payment == null) {
                newDifferences.add(new ReconciliationDifference(
                        0, file.id(), record.id(), null, record.billerReference(),
                        null, record.amount(), DifferenceType.MISSING_IN_PAYLINK,
                        ReviewStatus.OPEN, null, clock.instant()));
                continue;
            }
            seenPayments.add(payment.id());
            reconcileRecord(file, record, payment, newDifferences);
        }

        for (PaymentView payment : payments) {
            if (seenPayments.contains(payment.id())) {
                continue;
            }
            if (payment.status() == PaymentStatus.COMPLETED) {
                newDifferences.add(new ReconciliationDifference(
                        0, file.id(), null, payment.id(), billerReferenceOf(payment),
                        payment.billAmount(), null, DifferenceType.MISSING_IN_SETTLEMENT,
                        ReviewStatus.OPEN, null, clock.instant()));
            } else if ((payment.status() == PaymentStatus.UNKNOWN
                    || payment.status() == PaymentStatus.SENT_TO_BILLER)
                    && isClosed(file.businessDate())) {
                paymentService.applyCallback(new BillerCallbackCommand(
                        billerReferenceOf(payment),
                        "RECON-ABSENT-" + file.id() + "-" + payment.id(),
                        "REFUSED",
                        "Not listed in closed settlement file " + file.id()));
            }
        }

        for (ReconciliationDifference difference : newDifferences) {
            store.insertDifference(difference);
        }
        SettlementFile updated = store.markReconciled(file.id(), clock.instant());
        ReconciliationReport report = buildReport(updated, records,
                store.differencesOfFile(file.id()));
        audit.record("SYSTEM", "reconciliation-service", "RECONCILE_SETTLEMENT_FILE",
                "settlement_file", String.valueOf(file.id()),
                "Matched " + report.matchedCount() + " of " + records.size() + " records");
        return report;
    }

    @Override
    public ReconciliationReport getReport(long settlementFileId) {
        SettlementFile file = store.findFile(settlementFileId).orElseThrow(
                () -> ApiException.notFound("SETTLEMENT_FILE_NOT_FOUND",
                        "Settlement file " + settlementFileId + " does not exist"));
        if (file.reconciledAt() == null) {
            throw ApiException.conflict("SETTLEMENT_NOT_RECONCILED",
                    "Settlement file " + settlementFileId + " has not been reconciled yet");
        }
        return buildReport(file, store.recordsOf(settlementFileId),
                store.differencesOfFile(settlementFileId));
    }

    @Override
    public List<ReconciliationDifferenceView> listDifferences(ReviewStatus status) {
        return store.findDifferences(status).stream().map(ReconciliationServiceImpl::toView).toList();
    }

    @Override
    public ReconciliationDifferenceView decideDifference(long differenceId, ReviewStatus decision,
                                                         Long staffUserId, String reason, String actor) {
        if (decision == null || decision == ReviewStatus.OPEN) {
            throw ApiException.badRequest("INVALID_REVIEW_STATUS",
                    "Decision must be REVIEWED or DISMISSED");
        }
        ReconciliationDifference difference = store.findDifference(differenceId).orElseThrow(
                () -> ApiException.notFound("DIFFERENCE_NOT_FOUND",
                        "Difference " + differenceId + " does not exist"));
        if (difference.reviewStatus() != ReviewStatus.OPEN) {
            throw ApiException.conflict("DIFFERENCE_ALREADY_DECIDED",
                    "Difference " + differenceId + " is already " + difference.reviewStatus());
        }
        ReconciliationDifference updated = store.updateDifferenceReview(
                differenceId, decision, staffUserId, clock.instant());
        audit.record("STAFF", actor == null || actor.isBlank() ? "api" : actor,
                "RECONCILIATION_DIFFERENCE_" + decision.name(),
                "reconciliation_difference", String.valueOf(differenceId),
                reason == null || reason.isBlank() ? decision.name() : reason);
        return toView(updated);
    }

    private void reconcileRecord(SettlementFile file, SettlementRecord record,
                                 PaymentView payment, List<ReconciliationDifference> differences) {
        boolean filePaid = isPaidStatus(record.status());
        boolean fileRefused = isRefusedStatus(record.status());
        boolean sameAmount = payment.billAmount().compareTo(record.amount()) == 0;

        if (payment.status() == PaymentStatus.COMPLETED) {
            if (filePaid && sameAmount) {
                return;
            }
            DifferenceType type = filePaid ? DifferenceType.AMOUNT_MISMATCH : DifferenceType.STATUS_MISMATCH;
            differences.add(new ReconciliationDifference(
                    0, file.id(), record.id(), payment.id(), record.billerReference(),
                    payment.billAmount(), record.amount(), type,
                    ReviewStatus.OPEN, null, clock.instant()));
            return;
        }

        if (payment.status() == PaymentStatus.FAILED || payment.status() == PaymentStatus.REFUNDED) {
            if (filePaid) {
                differences.add(new ReconciliationDifference(
                        0, file.id(), record.id(), payment.id(), record.billerReference(),
                        payment.billAmount(), record.amount(),
                        DifferenceType.SETTLEMENT_CONTRADICTS_FAILED,
                        ReviewStatus.OPEN, null, clock.instant()));
            } else if (fileRefused && !sameAmount) {
                differences.add(new ReconciliationDifference(
                        0, file.id(), record.id(), payment.id(), record.billerReference(),
                        payment.billAmount(), record.amount(), DifferenceType.AMOUNT_MISMATCH,
                        ReviewStatus.OPEN, null, clock.instant()));
            } else if (!fileRefused && !filePaid) {
                differences.add(new ReconciliationDifference(
                        0, file.id(), record.id(), payment.id(), record.billerReference(),
                        payment.billAmount(), record.amount(), DifferenceType.STATUS_MISMATCH,
                        ReviewStatus.OPEN, null, clock.instant()));
            }
            return;
        }

        if (payment.status() == PaymentStatus.UNKNOWN || payment.status() == PaymentStatus.SENT_TO_BILLER) {
            if (filePaid && sameAmount) {
                paymentService.applyCallback(new BillerCallbackCommand(
                        billerReferenceOf(payment),
                        "RECON-" + file.id() + "-" + record.id(),
                        "CONFIRMED",
                        "Settlement file " + file.id() + " lists the payment as paid"));
                return;
            }
            if (fileRefused && sameAmount) {
                paymentService.applyCallback(new BillerCallbackCommand(
                        billerReferenceOf(payment),
                        "RECON-" + file.id() + "-" + record.id(),
                        "REFUSED",
                        "Settlement file " + file.id() + " lists the payment as refused"));
                return;
            }
            differences.add(new ReconciliationDifference(
                    0, file.id(), record.id(), payment.id(), record.billerReference(),
                    payment.billAmount(), record.amount(),
                    filePaid ? DifferenceType.AMOUNT_MISMATCH : DifferenceType.STATUS_MISMATCH,
                    ReviewStatus.OPEN, null, clock.instant()));
            return;
        }

        if (filePaid) {
            differences.add(new ReconciliationDifference(
                    0, file.id(), record.id(), payment.id(), record.billerReference(),
                    payment.billAmount(), record.amount(),
                    DifferenceType.SETTLEMENT_CONTRADICTS_FAILED,
                    ReviewStatus.OPEN, null, clock.instant()));
        } else if (!fileRefused) {
            differences.add(new ReconciliationDifference(
                    0, file.id(), record.id(), payment.id(), record.billerReference(),
                    payment.billAmount(), record.amount(), DifferenceType.STATUS_MISMATCH,
                    ReviewStatus.OPEN, null, clock.instant()));
        }
    }

    private ReconciliationReport buildReport(SettlementFile file, List<SettlementRecord> records,
                                             List<ReconciliationDifference> differences) {
        Set<Long> flaggedRecords = new HashSet<>();
        for (ReconciliationDifference difference : differences) {
            if (difference.settlementRecordId() != null) {
                flaggedRecords.add(difference.settlementRecordId());
            }
        }
        int matched = Math.max(0, records.size() - flaggedRecords.size());
        List<ReconciliationDifferenceView> views = differences.stream()
                .map(ReconciliationServiceImpl::toView)
                .toList();
        return new ReconciliationReport(file.id(), file.billerId(), file.businessDate(),
                records.size(), matched, views,
                file.reconciledAt() != null ? file.reconciledAt() : clock.instant());
    }

    private boolean isClosed(LocalDate businessDate) {
        LocalDate today = LocalDate.now(clock.withZone(CAIRO));
        return businessDate.isBefore(today);
    }

    private static boolean isPaidStatus(String status) {
        String value = status == null ? "" : status.trim().toUpperCase();
        return value.equals("PAID") || value.equals("SUCCESS") || value.equals("COMPLETED")
                || value.equals("CONFIRMED");
    }

    private static boolean isRefusedStatus(String status) {
        String value = status == null ? "" : status.trim().toUpperCase();
        return value.equals("REFUSED") || value.equals("FAILED") || value.equals("DECLINED");
    }

    private static String billerReferenceOf(PaymentView payment) {
        return payment.billerReference() != null && !payment.billerReference().isBlank()
                ? payment.billerReference()
                : payment.reference();
    }

    private static ReconciliationDifferenceView toView(ReconciliationDifference d) {
        return new ReconciliationDifferenceView(
                d.id(), d.settlementRecordId(), d.paymentId(), d.billerReference(),
                d.paylinkAmount(), d.billerAmount(), d.differenceType(),
                d.reviewStatus(), d.createdAt());
    }
}