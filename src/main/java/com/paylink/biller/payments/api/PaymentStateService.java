package com.paylink.biller.payments.api;

import com.paylink.biller.api.BillerOutcome;
import java.util.UUID;

/** Payment state transitions needed by timeout/retry handling (FR-11, FR-13). */
public interface PaymentStateService {

    PaymentStatus getStatus(UUID paymentId);

    boolean isUnknown(UUID paymentId);

    void markSentToBiller(UUID paymentId, String billerReference);

    void markUnknown(UUID paymentId, String billerReference, String reason);

    /**
     * Applies a definitive biller outcome to a payment in SENT_TO_BILLER or UNKNOWN.
     * Returns true if the state changed, false if already final/unchanged.
     */
    boolean applyBillerOutcome(UUID paymentId, BillerOutcome outcome, String billerReference, String reason);
}