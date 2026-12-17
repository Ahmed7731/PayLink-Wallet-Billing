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
import com.paylink.reconciliation.api.ReconciliationDifferenceView;
import com.paylink.reconciliation.api.ReconciliationReport;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.infrastructure.memory.InMemoryReconciliationStore;
import com.paylink.support.PaymentFixture;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Hard case 7: the settlement file lists a payment PayLink has as Failed/Refunded.
 * Required outcome: the difference is flagged in the reconciliation report for support; no money moves.
 */
class ReconciliationHardCase7Test {

    @Test
    void settlementListingARefundedPaymentIsFlaggedWithoutMovingMoney() {
        PaymentFixture fixture = new PaymentFixture();
        InMemoryReconciliationStore store = new InMemoryReconciliationStore();
        ReconciliationServiceImpl service = new ReconciliationServiceImpl(
                store, fixture.payments, fixture.events, fixture.audit, fixture.clock);

        AccountView sara = fixture.customer("1000.00");
        BillerServiceView svc = fixture.electricityService();

        fixture.billers.paymentOutcome = BillerOutcome.REFUSED;
        InquiryView inquiry = fixture.payments.inquire(new InquiryCommand(
                sara.id(), svc.id(), Map.of("meterNumber", "12345678"), Money.ZERO, "sara"));
        PaymentView refunded = fixture.payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), "hc7-key-1", "sara"));
        assertEquals(PaymentStatus.REFUNDED, refunded.status());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));

        store.setPayments(List.of(fixture.payments.getPayment(refunded.id())));

        LocalDate businessDate = LocalDate.of(2026, 12, 15);
        SettlementFileView file = service.ingest(new IngestSettlementFileCommand(
                svc.billerId(), businessDate, "electroco-2026-12-15.csv",
                List.of(new SettlementRecordInput(refunded.billerReference(),
                        refunded.billAmount(), "PAID"))));

        ReconciliationReport report = service.reconcile(file.id());

        assertEquals(1, report.differences().size());
        assertEquals(DifferenceType.SETTLEMENT_CONTRADICTS_FAILED,
                report.differences().get(0).differenceType());
        assertEquals(ReviewStatus.OPEN, report.differences().get(0).reviewStatus());
        assertEquals(0, report.matchedCount());

        assertEquals(PaymentStatus.REFUNDED, fixture.payments.getPayment(refunded.id()).status());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));

        assertTrue(fixture.audit.entries().stream().anyMatch(e ->
                "RECONCILE_SETTLEMENT_FILE".equals(e.action())
                        && e.entityId().equals(String.valueOf(file.id()))));
    }

    @Test
    void settlementListingAFailedPaymentIsFlaggedWithoutMovingMoney() {
        PaymentFixture fixture = new PaymentFixture();
        InMemoryReconciliationStore store = new InMemoryReconciliationStore();
        ReconciliationServiceImpl service = new ReconciliationServiceImpl(
                store, fixture.payments, fixture.events, fixture.audit, fixture.clock);

        AccountView sara = fixture.customer("1000.00");
        BillerServiceView svc = fixture.electricityService();

        UUID paymentId = UUID.randomUUID();
        String billerReference = "EC-9001-PAY-PL-FAILED1";
        PaymentView failedPayment = new PaymentView(
                paymentId,
                "PL-FAILED1",
                sara.id(),
                null,
                svc.id(),
                null,
                billerReference,
                Money.of("350.00"),
                Money.of("2.50"),
                Money.of("352.50"),
                PaymentStatus.FAILED,
                "The biller refused the payment",
                fixture.clock.instant(),
                fixture.clock.instant());

        store.setPayments(List.of(failedPayment));

        LocalDate businessDate = LocalDate.of(2026, 12, 15);
        SettlementFileView file = service.ingest(new IngestSettlementFileCommand(
                svc.billerId(), businessDate, "electroco-failed-2026-12-15.csv",
                List.of(new SettlementRecordInput(billerReference, Money.of("350.00"), "PAID"))));

        ReconciliationReport report = service.reconcile(file.id());

        assertEquals(1, report.differences().size());
        ReconciliationDifferenceView difference = report.differences().get(0);
        assertEquals(DifferenceType.SETTLEMENT_CONTRADICTS_FAILED, difference.differenceType());
        assertEquals(paymentId, difference.paymentId());
        assertEquals(billerReference, difference.billerReference());
        assertEquals(Money.of("350.00"), difference.paylinkAmount());
        assertEquals(Money.of("350.00"), difference.billerAmount());
        assertEquals(ReviewStatus.OPEN, difference.reviewStatus());
        assertEquals(0, report.matchedCount());

        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(0, fixture.billers.queries);
        assertEquals(0, fixture.billers.payments);

        ReconciliationDifferenceView reviewed = service.decideDifference(
                difference.id(), ReviewStatus.REVIEWED, 1L,
                "Checked with biller statement", "support1");
        assertEquals(ReviewStatus.REVIEWED, reviewed.reviewStatus());
        assertTrue(fixture.audit.entries().stream().anyMatch(e ->
                "RECONCILIATION_DIFFERENCE_REVIEWED".equals(e.action())
                        && e.entityId().equals(String.valueOf(difference.id()))));
    }
}