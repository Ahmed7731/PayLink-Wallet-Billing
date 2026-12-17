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
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.api.SettlementFileView;
import com.paylink.reconciliation.api.SettlementRecordInput;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.infrastructure.memory.InMemoryReconciliationStore;
import com.paylink.support.PaymentFixture;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Hard case 7: settlement file lists a payment PayLink has as Failed/Refunded -> flag, no money moves. */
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
}