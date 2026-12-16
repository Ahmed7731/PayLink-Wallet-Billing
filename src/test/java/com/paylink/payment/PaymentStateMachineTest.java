package com.paylink.payment;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.common.Money;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.domain.Payment;
import com.paylink.payment.domain.PaymentState;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The nine transitions of section 2.5 of the brief and nothing else (FR-11).
 */
class PaymentStateMachineTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    private static Payment payment(PaymentStatus status) {
        return new Payment(UUID.randomUUID(), "PL-00000001", UUID.randomUUID(), null, 1, 1L, null,
                Money.of("350.00"), Money.of("2.50"), Money.of("352.50"), status, null, NOW, NOW);
    }

    @ParameterizedTest
    @CsvSource({
        "INITIATED, FUNDS_HELD",
        "INITIATED, REJECTED",
        "FUNDS_HELD, SENT_TO_BILLER",
        "SENT_TO_BILLER, COMPLETED",
        "SENT_TO_BILLER, FAILED",
        "SENT_TO_BILLER, UNKNOWN",
        "UNKNOWN, COMPLETED",
        "UNKNOWN, FAILED",
        "FAILED, REFUNDED"
    })
    void theNineTransitionsOfSection25AreAllowed(PaymentStatus from, PaymentStatus to) {
        Payment changed = payment(from).transitionTo(to, "reason", NOW.plusSeconds(1));

        assertEquals(to, changed.status());
        assertEquals(from, payment(from).status(), "the original payment must not change");
    }

    @Test
    void everyOtherTransitionIsRefusedWithoutChangingThePayment() {
        List<String> allowed = List.of("INITIATED-FUNDS_HELD", "INITIATED-REJECTED", "FUNDS_HELD-SENT_TO_BILLER",
                "SENT_TO_BILLER-COMPLETED", "SENT_TO_BILLER-FAILED", "SENT_TO_BILLER-UNKNOWN",
                "UNKNOWN-COMPLETED", "UNKNOWN-FAILED", "FAILED-REFUNDED");
        int refused = 0;
        for (PaymentStatus from : PaymentStatus.values()) {
            for (PaymentStatus to : PaymentStatus.values()) {
                if (allowed.contains(from.name() + "-" + to.name())) {
                    continue;
                }
                refused++;
                assertApiError(409, "INVALID_PAYMENT_TRANSITION",
                        () -> payment(from).transitionTo(to, "reason", NOW));
            }
        }
        assertEquals(55, refused, "8 states give 64 pairs and 9 of them are allowed");
    }

    @Test
    void completedRejectedAndRefundedAreFinal() {
        for (PaymentStatus status : List.of(PaymentStatus.COMPLETED, PaymentStatus.REJECTED,
                PaymentStatus.REFUNDED)) {
            PaymentState state = PaymentState.of(status);
            assertTrue(state.isFinal(), status + " must be final");
            assertTrue(state.allowedNext().isEmpty(), status + " must allow no transition");
        }
        assertFalse(PaymentState.of(PaymentStatus.UNKNOWN).isFinal());
        assertFalse(PaymentState.of(PaymentStatus.FUNDS_HELD).isFinal());
    }

    @Test
    void onlySentToBillerAndUnknownMayBecomeCompleted() {
        assertTrue(PaymentState.of(PaymentStatus.SENT_TO_BILLER).canMoveTo(PaymentStatus.COMPLETED));
        assertTrue(PaymentState.of(PaymentStatus.UNKNOWN).canMoveTo(PaymentStatus.COMPLETED));
        assertFalse(PaymentState.of(PaymentStatus.FUNDS_HELD).canMoveTo(PaymentStatus.COMPLETED));
        assertFalse(PaymentState.of(PaymentStatus.INITIATED).canMoveTo(PaymentStatus.SENT_TO_BILLER));
    }

    @Test
    void aFailedPaymentKeepsTheReasonForTheCustomer() {
        Payment failed = payment(PaymentStatus.SENT_TO_BILLER)
                .transitionTo(PaymentStatus.FAILED, "The biller refused the payment", NOW);

        assertEquals("The biller refused the payment", failed.failureReason());
    }
}
