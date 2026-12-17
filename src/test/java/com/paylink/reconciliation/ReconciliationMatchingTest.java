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
import com.paylink.reconciliation.api.DifferenceType;
import com.paylink.reconciliation.api.IngestSettlementFileCommand;
import com.paylink.reconciliation.api.ReconciliationReport;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.infrastructure.memory.InMemoryReconciliationStore;
import com.paylink.support.PaymentFixture;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReconciliationMatchingTest {

    @Test
    void matchedMismatchMissingAndIdempotentReconcile() {
        PaymentFixture fixture = new PaymentFixture();
        InMemoryReconciliationStore store = new InMemoryReconciliationStore();
        ReconciliationServiceImpl service = new ReconciliationServiceImpl(
                store, fixture.payments, fixture.events, fixture.audit, fixture.clock);
        AccountView sara = fixture.customer("5000.00");
        BillerServiceView svc = fixture.electricityService();

        // two completed payments
        fixture.billers.paymentOutcome = BillerOutcome.CONFIRMED;
        PaymentView p1 = pay(fixture, sara, svc, "match-1");
        PaymentView p2 = pay(fixture, sara, svc, "match-2");
        PaymentView p3 = pay(fixture, sara, svc, "match-3");
        assertEquals(PaymentStatus.COMPLETED, p1.status());

        store.setPayments(List.of(
                fixture.payments.getPayment(p1.id()),
                fixture.payments.getPayment(p2.id()),
                fixture.payments.getPayment(p3.id())));

        SettlementFileView file = service.ingest(new IngestSettlementFileCommand(
                svc.billerId(), LocalDate.of(2026, 12, 15), "file.csv",
                List.of(
                        new SettlementRecordInput(p1.billerReference(), p1.billAmount(), "PAID"),
                        new SettlementRecordInput(p2.billerReference(), Money.of("300.00"), "PAID"),
                        new SettlementRecordInput("UNKNOWN-REF-1", Money.of("50.00"), "PAID"))));

        ReconciliationReport report = service.reconcile(file.id());

        // p3 is completed but absent from settlement -> MISSING_IN_SETTLEMENT
        // p2 amount mismatch -> AMOUNT_MISMATCH
        // UNKNOWN-REF-1 not in paylink -> MISSING_IN_PAYLINK
        // p1 matched
        assertEquals(3, report.differences().size());
        assertEquals(1, report.matchedCount());
        assertTrue(report.differences().stream()
                .anyMatch(d -> d.differenceType() == DifferenceType.MISSING_IN_SETTLEMENT));
        assertTrue(report.differences().stream()
                .anyMatch(d -> d.differenceType() == DifferenceType.AMOUNT_MISMATCH));
        assertTrue(report.differences().stream()
                .anyMatch(d -> d.differenceType() == DifferenceType.MISSING_IN_PAYLINK));

        // Idempotency: second reconcile returns same report and adds no new differences
        ReconciliationReport again = service.reconcile(file.id());
        assertEquals(report.differences().size(), again.differences().size());
        assertEquals(3, store.findDifferences(null).size());
    }

    private PaymentView pay(PaymentFixture fixture, AccountView account, BillerServiceView svc, String key) {
        InquiryView inquiry = fixture.payments.inquire(new InquiryCommand(
                account.id(), svc.id(), Map.of("meterNumber", "12345678"), Money.ZERO, "sara"));
        return fixture.payments.pay(new InitiatePaymentCommand(
                account.id(), null, inquiry.inquiryReference(), key, "sara"));
    }
}