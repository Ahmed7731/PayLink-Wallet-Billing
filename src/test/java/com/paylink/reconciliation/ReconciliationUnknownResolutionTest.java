package com.paylink.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.payment.api.BillerOutcome;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.reconciliation.api.IngestSettlementFileCommand;
import com.paylink.reconciliation.api.ReconciliationReport;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.infrastructure.memory.InMemoryReconciliationStore;
import com.paylink.support.PaymentFixture;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** FR-13/FR-26, A-33, A-38: settlement resolves Unknown only when paid/absent from a closed file. */
class ReconciliationUnknownResolutionTest {

    private PaymentView createUnknown(PaymentFixture fixture, AccountView sara, BillerServiceView svc,
                                      String key) {
        fixture.billers.paymentOutcome = BillerOutcome.UNKNOWN;
        InquiryView inquiry = fixture.payments.inquire(new InquiryCommand(
                sara.id(), svc.id(), Map.of("meterNumber", "12345678"), Money.ZERO, "sara"));
        PaymentView p = fixture.payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), key, "sara"));
        assertEquals(PaymentStatus.UNKNOWN, p.status());
        return p;
    }

    @Test
    void unknownListedAsPaidInSettlementIsCompletedOnce() {
        PaymentFixture fixture = new PaymentFixture();
        InMemoryReconciliationStore store = new InMemoryReconciliationStore();
        ReconciliationServiceImpl service = new ReconciliationServiceImpl(
                store, fixture.payments, fixture.events, fixture.audit, fixture.clock);
        AccountView sara = fixture.customer("1000.00");
        BillerServiceView svc = fixture.electricityService();

        PaymentView unknown = createUnknown(fixture, sara, svc, "unk-paid-1");
        store.setPayments(List.of(fixture.payments.getPayment(unknown.id())));

        SettlementFileView file = service.ingest(new IngestSettlementFileCommand(
                svc.billerId(), LocalDate.of(2026, 12, 15), "file.csv",
                List.of(new SettlementRecordInput(unknown.billerReference(), unknown.billAmount(), "PAID"))));
        ReconciliationReport report = service.reconcile(file.id());

        assertEquals(0, report.differences().size());
        assertEquals(1, report.matchedCount());
        assertEquals(PaymentStatus.COMPLETED, fixture.payments.getPayment(unknown.id()).status());
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("2.50"), fixture.feeIncome());
    }

    @Test
    void unknownAbsentFromClosedFileIsRefundedOnce() {
        PaymentFixture fixture = new PaymentFixture();
        InMemoryReconciliationStore store = new InMemoryReconciliationStore();
        ReconciliationServiceImpl service = new ReconciliationServiceImpl(
                store, fixture.payments, fixture.events, fixture.audit, fixture.clock);
        AccountView sara = fixture.customer("1000.00");
        BillerServiceView svc = fixture.electricityService();

        PaymentView unknown = createUnknown(fixture, sara, svc, "unk-absent-closed-1");
        store.setPayments(List.of(fixture.payments.getPayment(unknown.id())));

        // Advance the clock so 2026-12-15 is in the past (closed settlement window).
        fixture.clock.advance(Duration.ofDays(1));
        SettlementFileView file = service.ingest(new IngestSettlementFileCommand(
                svc.billerId(), LocalDate.of(2026, 12, 15), "closed-file.csv", List.of()));
        ReconciliationReport report = service.reconcile(file.id());

        assertEquals(0, report.differences().size());
        assertEquals(PaymentStatus.REFUNDED, fixture.payments.getPayment(unknown.id()).status());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
    }

    @Test
    void unknownAbsentFromOpenFileStaysUnknownAndKeepsHold() {
        PaymentFixture fixture = new PaymentFixture();
        InMemoryReconciliationStore store = new InMemoryReconciliationStore();
        ReconciliationServiceImpl service = new ReconciliationServiceImpl(
                store, fixture.payments, fixture.events, fixture.audit, fixture.clock);
        AccountView sara = fixture.customer("1000.00");
        BillerServiceView svc = fixture.electricityService();

        PaymentView unknown = createUnknown(fixture, sara, svc, "unk-absent-open-1");
        store.setPayments(List.of(fixture.payments.getPayment(unknown.id())));

        // Clock is still on 2026-12-15, so this business date is not closed.
        SettlementFileView file = service.ingest(new IngestSettlementFileCommand(
                svc.billerId(), LocalDate.of(2026, 12, 15), "open-file.csv", List.of()));
        service.reconcile(file.id());

        assertEquals(PaymentStatus.UNKNOWN, fixture.payments.getPayment(unknown.id()).status());
        assertEquals(Money.of("352.50"), fixture.held(sara));
        assertTrue(fixture.held(sara).isPositive());
    }
}