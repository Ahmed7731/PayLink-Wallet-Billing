package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.StatusQueryRetry;
import com.paylink.biller.payments.api.PaymentStateService;
import com.paylink.biller.payments.api.PaymentStatus;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatusQueryRetryTest {

    @Test
    void executeStoresOutcomeAndUpdatesPaymentState() {
        UUID paymentId = UUID.randomUUID();

        BillerAdapter stub = new BillerAdapter() {
            @Override
            public InquiryResult inquiry(Map<String, String> customerInput) {
                throw new UnsupportedOperationException();
            }

            @Override
            public PaymentResult pay(BillerRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public PaymentResult queryStatus(String billerReference) {
                return PaymentResult.confirmed(billerReference);
            }
        };

        PaymentStateService fakeState = new PaymentStateService() {
            private boolean applied;

            @Override
            public PaymentStatus getStatus(UUID id) {
                return applied ? PaymentStatus.COMPLETED : PaymentStatus.UNKNOWN;
            }

            @Override
            public boolean isUnknown(UUID id) {
                return !applied;
            }

            @Override
            public void markSentToBiller(UUID id, String billerReference) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void markUnknown(UUID id, String billerReference, String reason) {
                throw new UnsupportedOperationException();
            }

            @Override
            public boolean applyBillerOutcome(
                    UUID id,
                    BillerOutcome outcome,
                    String billerReference,
                    String reason) {
                applied = true;
                return true;
            }
        };

        StatusQueryRetry retry = new StatusQueryRetry(
                paymentId,
                "BILLER-1",
                1,
                Instant.now(),
                stub,
                fakeState,
                null);

        retry.execute();

        assertEquals("CONFIRMED", retry.result());
        assertNotNull(retry.executedAt());
        assertTrue(retry.executedAt().isAfter(Instant.EPOCH));
        assertEquals(PaymentStatus.COMPLETED, fakeState.getStatus(paymentId));
    }
}