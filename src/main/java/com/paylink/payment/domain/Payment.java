package com.paylink.payment.domain;

import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.payment.api.PaymentStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * The payment aggregate. It owns the life cycle: every change of status goes through {@link #transitionTo}, which
 * asks the {@link PaymentState} of the current status whether the move is allowed. A refused move changes nothing.
 *
 * Stored in the table payment.
 */
public record Payment(UUID id, String reference, UUID accountId, UUID agentId, long billerServiceId, Long inquiryId,
                      String billerReference, Money billAmount, Money feeAmount, Money totalAmount,
                      PaymentStatus status, String failureReason, Instant createdAt, Instant updatedAt) {

    /**
     * The same payment in another state, or a 409 when section 2.5 of the brief does not allow that transition.
     * reason explains the change to the customer and to support.
     */
    public Payment transitionTo(PaymentStatus target, String reason, Instant now) {
        if (target == null) {
            throw ApiException.badRequest("INVALID_STATUS", "The target status is required");
        }
        PaymentState current = PaymentState.of(status);
        if (!current.canMoveTo(target)) {
            throw ApiException.conflict("INVALID_PAYMENT_TRANSITION",
                    "A payment in " + status + " cannot become " + target);
        }
        return new Payment(id, reference, accountId, agentId, billerServiceId, inquiryId, billerReference, billAmount,
                feeAmount, totalAmount, target,
                target == PaymentStatus.FAILED || target == PaymentStatus.REJECTED ? reason : failureReason,
                createdAt, now);
    }

    /** The reference the biller knows this payment by. It never changes, so a status query uses it. */
    public Payment withBillerReference(String newBillerReference, Instant now) {
        return new Payment(id, reference, accountId, agentId, billerServiceId, inquiryId,
                newBillerReference == null || newBillerReference.isBlank() ? billerReference : newBillerReference,
                billAmount, feeAmount, totalAmount, status, failureReason, createdAt, now);
    }

    /** True when the payment ended and another transition must be refused (FR-11). */
    public boolean isFinal() {
        return PaymentState.of(status).isFinal();
    }
}
