package com.paylink.reconciliation;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.events.EventPublisher;
import com.paylink.payment.api.BillerCallbackCommand;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.reconciliation.api.DifferenceType;
import com.paylink.reconciliation.api.IngestSettlementFileCommand;
import com.paylink.reconciliation.api.ReconciliationDifferenceView;
import com.paylink.reconciliation.api.ReconciliationReport;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.application.ReconciliationStore;
import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.SettlementFile;
import com.paylink.reconciliation.domain.SettlementRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

class ReconciliationServiceImplBranchTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final LocalDate OPEN_DATE = LocalDate.of(2026, 12, 15);
    private static final LocalDate CLOSED_DATE = LocalDate.of(2026, 12, 14);

    private ReconciliationStore store;
    private PaymentService paymentService;
    private EventPublisher events;
    private AuditRecorder audit;
    private ReconciliationServiceImpl service;

    @BeforeEach
    void setUp() {
        store = mock(ReconciliationStore.class);
        paymentService = mock(PaymentService.class);
        events = mock(EventPublisher.class);
        audit = mock(AuditRecorder.class);
        service = new ReconciliationServiceImpl(store, paymentService, events, audit, FIXED_CLOCK);

        doAnswer(inv -> ((Supplier<?>) inv.getArgument(0)).get()).when(store).inTransaction(any());
        when(store.insertDifference(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // ---------- helpers ----------

    private static SettlementFile file(long id, LocalDate date, Instant reconciledAt) {
        return new SettlementFile(id, 1L, date, "file.csv", NOW, reconciledAt);
    }

    private static SettlementRecord record(long id, long fileId, String ref, String amount, String status) {
        return new SettlementRecord(id, fileId, ref, Money.of(amount), status);
    }

    private static PaymentView payment(UUID id, String reference, String billerReference,
                                       String billAmount, PaymentStatus status) {
        return new PaymentView(id, reference, UUID.randomUUID(), null, 1L, null, billerReference,
                Money.of(billAmount), Money.of("2.50"), Money.of(billAmount).add(Money.of("2.50")),
                status, null, NOW, NOW);
    }

    private static ReconciliationDifference difference(long id, ReviewStatus status) {
        return new ReconciliationDifference(id, 10L, 5L, UUID.randomUUID(), "REF-1",
                Money.of("350.00"), Money.of("350.00"),
                DifferenceType.AMOUNT_MISMATCH, status, null, NOW);
    }

    private ArgumentCaptor<ReconciliationDifference> captureDifferences(int expected) {
        ArgumentCaptor<ReconciliationDifference> captor =
                ArgumentCaptor.forClass(ReconciliationDifference.class);
        verify(store, times(expected)).insertDifference(captor.capture());
        return captor;
    }

    private void stubReconcile(long fileId, LocalDate date, SettlementFile open,
                               List<SettlementRecord> records, List<PaymentView> payments) {
        SettlementFile reconciled = new SettlementFile(fileId, 1L, date, "file.csv", NOW, NOW);
        when(store.findFile(fileId)).thenReturn(Optional.of(open));
        when(store.recordsOf(fileId)).thenReturn(records);
        when(store.findPaymentsForBillerOnDate(1L, date)).thenReturn(payments);
        when(store.markReconciled(eq(fileId), any())).thenReturn(reconciled);
        when(store.differencesOfFile(fileId)).thenReturn(List.of());
    }

    // ---------- ingest ----------

    @Test
    void ingestRejectsAlreadyReceivedFile() {
        when(store.findFileByBillerDateName(1L, OPEN_DATE, "file.csv"))
                .thenReturn(Optional.of(file(1L, OPEN_DATE, null)));

        assertApiError(409, "SETTLEMENT_FILE_ALREADY_RECEIVED", () -> service.ingest(
                new IngestSettlementFileCommand(1L, OPEN_DATE, "file.csv", List.of())));
    }

    @Test
    void ingestConvertsDuplicateKeyOnInsertToConflict() {
        when(store.findFileByBillerDateName(1L, OPEN_DATE, "file.csv")).thenReturn(Optional.empty());
        when(store.insertFile(any())).thenThrow(new DuplicateKeyException("dup"));

        assertApiError(409, "SETTLEMENT_FILE_ALREADY_RECEIVED", () -> service.ingest(
                new IngestSettlementFileCommand(1L, OPEN_DATE, "file.csv", List.of())));
    }

    @Test
    void ingestStoresRecordsAndPublishesEvent() {
        when(store.findFileByBillerDateName(1L, OPEN_DATE, "file.csv")).thenReturn(Optional.empty());
        when(store.insertFile(any())).thenReturn(new SettlementFile(5L, 1L, OPEN_DATE, "file.csv", NOW, null));

        SettlementFileView view = service.ingest(new IngestSettlementFileCommand(
                1L, OPEN_DATE, "file.csv",
                List.of(new SettlementRecordInput("EC-1", Money.of("350.00"), "PAID"))));

        assertEquals(5L, view.id());
        assertEquals(1, view.recordCount());
        verify(store).insertRecords(any());
        verify(events).publish(any());
    }

    // ---------- reconcile ----------

    @Test
    void reconcileUnknownFileIsNotFound() {
        when(store.findFile(999L)).thenReturn(Optional.empty());

        assertApiError(404, "SETTLEMENT_FILE_NOT_FOUND", () -> service.reconcile(999L));
    }

    @Test
    void reconcileAlreadyReconciledReturnsReportWithoutRecomputing() {
        long fileId = 10L;
        when(store.findFile(fileId)).thenReturn(Optional.of(file(fileId, OPEN_DATE, NOW)));
        when(store.recordsOf(fileId)).thenReturn(List.of(
                record(1, fileId, "EC-1", "350.00", "PAID"),
                record(2, fileId, "EC-2", "120.00", "PAID")));
        when(store.differencesOfFile(fileId)).thenReturn(List.of(difference(1, ReviewStatus.OPEN)));

        ReconciliationReport report = service.reconcile(fileId);

        assertEquals(fileId, report.settlementFileId());
        assertEquals(1, report.differences().size());
        assertEquals(1, report.matchedCount());
        verify(store, never()).findPaymentsForBillerOnDate(any(Long.class), any(LocalDate.class));
    }

    @Test
    void reconcileDuplicateSettlementLineIsFlagged() {
        long fileId = 10L;
        UUID paymentId = UUID.randomUUID();
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(
                        record(1, fileId, "REF-1", "350.00", "PAID"),
                        record(2, fileId, "REF-1", "350.00", "PAID")),
                List.of(payment(paymentId, "PL-1", "REF-1", "350.00", PaymentStatus.COMPLETED)));

        service.reconcile(fileId);

        ArgumentCaptor<ReconciliationDifference> captor = captureDifferences(1);
        assertEquals(DifferenceType.DUPLICATE_SETTLEMENT_LINE, captor.getValue().differenceType());
        assertEquals(paymentId, captor.getValue().paymentId());
    }

    @Test
    void reconcileMissingInPaylinkIsFlagged() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "UNKNOWN-REF", "50.00", "PAID")),
                List.of());

        service.reconcile(fileId);

        ArgumentCaptor<ReconciliationDifference> captor = captureDifferences(1);
        assertEquals(DifferenceType.MISSING_IN_PAYLINK, captor.getValue().differenceType());
    }

    @Test
    void reconcileCompletedPaidSameAmountMatches() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "PAID")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.COMPLETED)));

        service.reconcile(fileId);

        verify(store, never()).insertDifference(any());
    }

    @Test
    void reconcileCompletedPaidDifferentAmountIsMismatch() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "300.00", "PAID")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.COMPLETED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.AMOUNT_MISMATCH, captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileCompletedWithRefusedLineIsStatusMismatch() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "REFUSED")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.COMPLETED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.STATUS_MISMATCH, captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileFailedPaymentListedAsPaidIsContradiction() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "PAID")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.FAILED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.SETTLEMENT_CONTRADICTS_FAILED,
                captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileFailedPaymentWithRefusedSameAmountMatches() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "REFUSED")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.FAILED)));

        service.reconcile(fileId);

        verify(store, never()).insertDifference(any());
    }

    @Test
    void reconcileFailedPaymentWithRefusedDifferentAmountIsMismatch() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "300.00", "REFUSED")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.REFUNDED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.AMOUNT_MISMATCH, captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileFailedPaymentWithUnknownStatusIsStatusMismatch() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "PENDING")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.FAILED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.STATUS_MISMATCH, captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileUnknownPaymentPaidSameAmountConfirmsViaCallback() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "PAID")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.UNKNOWN)));

        service.reconcile(fileId);

        verify(paymentService).applyCallback(argThat(
                (BillerCallbackCommand c) -> "CONFIRMED".equals(c.outcome())));
        verify(store, never()).insertDifference(any());
    }

    @Test
    void reconcileUnknownPaymentRefusedSameAmountRefusesViaCallback() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "REFUSED")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.UNKNOWN)));

        service.reconcile(fileId);

        verify(paymentService).applyCallback(argThat(
                (BillerCallbackCommand c) -> "REFUSED".equals(c.outcome())));
        verify(store, never()).insertDifference(any());
    }

    @Test
    void reconcileUnknownPaymentPaidDifferentAmountIsMismatch() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "300.00", "PAID")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.UNKNOWN)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.AMOUNT_MISMATCH, captureDifferences(1).getValue().differenceType());
        verify(paymentService, never()).applyCallback(any());
    }

    @Test
    void reconcileUnknownPaymentNonPaidNonRefusedIsStatusMismatch() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "PENDING")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.SENT_TO_BILLER)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.STATUS_MISMATCH, captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileOtherStatusPaymentListedAsPaidIsContradiction() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "PAID")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.INITIATED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.SETTLEMENT_CONTRADICTS_FAILED,
                captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileOtherStatusPaymentNonPaidNonRefusedIsStatusMismatch() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(record(1, fileId, "REF-1", "350.00", "PENDING")),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.INITIATED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.STATUS_MISMATCH, captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileAbsentCompletedPaymentIsMissingInSettlement() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.COMPLETED)));

        service.reconcile(fileId);

        assertEquals(DifferenceType.MISSING_IN_SETTLEMENT, captureDifferences(1).getValue().differenceType());
    }

    @Test
    void reconcileAbsentUnknownInClosedFileIsRefused() {
        long fileId = 10L;
        stubReconcile(fileId, CLOSED_DATE, file(fileId, CLOSED_DATE, null),
                List.of(),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.UNKNOWN)));

        service.reconcile(fileId);

        verify(paymentService).applyCallback(argThat(
                (BillerCallbackCommand c) -> "REFUSED".equals(c.outcome())
                        && c.reason().contains("Not listed in closed settlement file")));
    }

    @Test
    void reconcileAbsentUnknownInOpenFileDoesNothing() {
        long fileId = 10L;
        stubReconcile(fileId, OPEN_DATE, file(fileId, OPEN_DATE, null),
                List.of(),
                List.of(payment(UUID.randomUUID(), "PL-1", "REF-1", "350.00", PaymentStatus.SENT_TO_BILLER)));

        service.reconcile(fileId);

        verify(paymentService, never()).applyCallback(any());
        verify(store, never()).insertDifference(any());
    }

    // ---------- getReport ----------

    @Test
    void getReportUnknownFileIsNotFound() {
        when(store.findFile(99L)).thenReturn(Optional.empty());
        assertApiError(404, "SETTLEMENT_FILE_NOT_FOUND", () -> service.getReport(99L));
    }

    @Test
    void getReportNotReconciledIsConflict() {
        when(store.findFile(10L)).thenReturn(Optional.of(file(10L, OPEN_DATE, null)));
        assertApiError(409, "SETTLEMENT_NOT_RECONCILED", () -> service.getReport(10L));
    }

    @Test
    void getReportReturnsReportForReconciledFile() {
        when(store.findFile(10L)).thenReturn(Optional.of(file(10L, OPEN_DATE, NOW)));
        when(store.recordsOf(10L)).thenReturn(List.of(
                record(1, 10L, "EC-1", "350.00", "PAID")));
        when(store.differencesOfFile(10L)).thenReturn(List.of(difference(1, ReviewStatus.OPEN)));

        ReconciliationReport report = service.getReport(10L);

        assertEquals(10L, report.settlementFileId());
        assertEquals(0, report.matchedCount());
        assertEquals(1, report.differences().size());
    }

    // ---------- listDifferences ----------

    @Test
    void listDifferencesMapsStoreResults() {
        when(store.findDifferences(ReviewStatus.OPEN)).thenReturn(List.of(difference(1, ReviewStatus.OPEN)));

        List<ReconciliationDifferenceView> views = service.listDifferences(ReviewStatus.OPEN);

        assertEquals(1, views.size());
        assertEquals(DifferenceType.AMOUNT_MISMATCH, views.get(0).differenceType());
        assertEquals(ReviewStatus.OPEN, views.get(0).reviewStatus());
    }

    // ---------- decideDifference ----------

    @Test
    void decideDifferenceRejectsNullAndOpenDecision() {
        assertApiError(400, "INVALID_REVIEW_STATUS", () -> service.decideDifference(1L, null, 1L, "r", "a"));
        assertApiError(400, "INVALID_REVIEW_STATUS",
                () -> service.decideDifference(1L, ReviewStatus.OPEN, 1L, "r", "a"));
    }

    @Test
    void decideDifferenceNotFoundIs404() {
        when(store.findDifference(1L)).thenReturn(Optional.empty());
        assertApiError(404, "DIFFERENCE_NOT_FOUND",
                () -> service.decideDifference(1L, ReviewStatus.REVIEWED, 1L, "r", "a"));
    }

    @Test
    void decideDifferenceAlreadyDecidedIs409() {
        when(store.findDifference(1L)).thenReturn(Optional.of(difference(1L, ReviewStatus.REVIEWED)));
        assertApiError(409, "DIFFERENCE_ALREADY_DECIDED",
                () -> service.decideDifference(1L, ReviewStatus.REVIEWED, 1L, "r", "a"));
    }

    @Test
    void decideDifferenceSuccessUsesDefaultsWhenReasonAndActorAreMissing() {
        ReconciliationDifference open = difference(1L, ReviewStatus.OPEN);
        ReconciliationDifference reviewed = new ReconciliationDifference(1L, 10L, 5L, open.paymentId(),
                "REF-1", Money.of("350.00"), Money.of("350.00"),
                DifferenceType.AMOUNT_MISMATCH, ReviewStatus.REVIEWED, 2L, NOW);
        when(store.findDifference(1L)).thenReturn(Optional.of(open));
        when(store.updateDifferenceReview(1L, ReviewStatus.REVIEWED, 2L, NOW)).thenReturn(reviewed);

        ReconciliationDifferenceView view = service.decideDifference(
                1L, ReviewStatus.REVIEWED, 2L, null, null);

        assertEquals(ReviewStatus.REVIEWED, view.reviewStatus());
        verify(audit).record("STAFF", "api", "RECONCILIATION_DIFFERENCE_REVIEWED",
                "reconciliation_difference", "1", "REVIEWED");
    }

    @Test
    void decideDifferenceSuccessPassesActorAndReason() {
        ReconciliationDifference open = difference(1L, ReviewStatus.OPEN);
        ReconciliationDifference dismissed = new ReconciliationDifference(1L, 10L, 5L, open.paymentId(),
                "REF-1", Money.of("350.00"), Money.of("350.00"),
                DifferenceType.AMOUNT_MISMATCH, ReviewStatus.DISMISSED, 2L, NOW);
        when(store.findDifference(1L)).thenReturn(Optional.of(open));
        when(store.updateDifferenceReview(1L, ReviewStatus.DISMISSED, 2L, NOW)).thenReturn(dismissed);

        ReconciliationDifferenceView view = service.decideDifference(
                1L, ReviewStatus.DISMISSED, 2L, "Not a real issue", "support1");

        assertEquals(ReviewStatus.DISMISSED, view.reviewStatus());
        verify(audit).record("STAFF", "support1", "RECONCILIATION_DIFFERENCE_DISMISSED",
                "reconciliation_difference", "1", "Not a real issue");
    }
}