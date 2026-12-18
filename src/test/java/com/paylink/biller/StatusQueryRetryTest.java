package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.paylink.biller.application.StatusQueryRetry;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatusQueryRetryTest {

    @Test
    void executeQueriesUnknownPaymentAndRecordsResult() {
        UUID paymentId = UUID.randomUUID();
        PaymentView unknown = new PaymentView(paymentId, "PL-1", UUID.randomUUID(), null, 1L, 1L, "REF-1",
                com.paylink.common.Money.of("100.00"), com.paylink.common.Money.ZERO,
                com.paylink.common.Money.of("100.00"), PaymentStatus.UNKNOWN, null,
                Instant.now(), Instant.now());

        PaymentService fake = new PaymentService() {
            @Override public com.paylink.payment.api.InquiryView inquire(com.paylink.payment.api.InquiryCommand c) { throw new UnsupportedOperationException(); }
            @Override public com.paylink.payment.api.InquiryView getInquiry(String r) { throw new UnsupportedOperationException(); }
            @Override public PaymentView pay(com.paylink.payment.api.InitiatePaymentCommand c) { throw new UnsupportedOperationException(); }
            @Override public PaymentView getPayment(UUID id) { return unknown; }
            @Override public PaymentView getPaymentByReference(String r) { throw new UnsupportedOperationException(); }
            @Override public java.util.List<PaymentView> listPaymentsOfAccount(UUID id, int p, int s) { throw new UnsupportedOperationException(); }
            @Override public java.util.List<com.paylink.payment.api.PaymentTransitionView> history(UUID id) { throw new UnsupportedOperationException(); }
            @Override public PaymentView queryStatus(UUID id, String actor) { return unknown; }
            @Override public PaymentView applyCallback(com.paylink.payment.api.BillerCallbackCommand c) { throw new UnsupportedOperationException(); }
            @Override public com.paylink.payment.api.RefundRequestView requestRefund(UUID id, UUID by, String r) { throw new UnsupportedOperationException(); }
            @Override public com.paylink.payment.api.RefundRequestView decideRefund(long id, boolean a, Long s, String r, String actor) { throw new UnsupportedOperationException(); }
            @Override public java.util.List<com.paylink.payment.api.RefundRequestView> listRefundRequests(com.paylink.payment.api.RefundStatus s) { throw new UnsupportedOperationException(); }
        };

        StatusQueryRetry retry = new StatusQueryRetry(paymentId, 1, Instant.now(), fake, null);
        retry.execute();

        assertEquals("UNKNOWN", retry.result());
        assertNotNull(retry.executedAt());
    }
}