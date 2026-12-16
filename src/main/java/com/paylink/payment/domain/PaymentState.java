package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;
import java.util.Set;

/**
 * The State pattern of the payment (FR-11, section 2.5 of the brief). Each state knows the states it may become,
 * so a rule about the life cycle is in one small class instead of a list of ifs in the payment service.
 *
 * Only the nine transitions of section 2.5 exist:
 *
 * <pre>
 * Initiated    -> FundsHeld, Rejected
 * FundsHeld    -> SentToBiller
 * SentToBiller -> Completed, Failed, Unknown
 * Unknown      -> Completed, Failed
 * Failed       -> Refunded
 * Completed, Rejected and Refunded are final.
 * </pre>
 *
 * A state is immutable and shared, so the objects are created once by {@link #of(PaymentStatus)}.
 */
public abstract class PaymentState {

    private static final PaymentState INITIATED = new InitiatedState();
    private static final PaymentState FUNDS_HELD = new FundsHeldState();
    private static final PaymentState SENT_TO_BILLER = new SentToBillerState();
    private static final PaymentState COMPLETED = new CompletedState();
    private static final PaymentState FAILED = new FailedState();
    private static final PaymentState UNKNOWN = new UnknownState();
    private static final PaymentState REJECTED = new RejectedState();
    private static final PaymentState REFUNDED = new RefundedState();

    private final PaymentStatus status;
    private final boolean finalState;
    private final Set<PaymentStatus> next;

    protected PaymentState(PaymentStatus status, boolean finalState, PaymentStatus... next) {
        this.status = status;
        this.finalState = finalState;
        this.next = Set.of(next);
    }

    public static PaymentState of(PaymentStatus status) {
        switch (status) {
            case INITIATED:
                return INITIATED;
            case FUNDS_HELD:
                return FUNDS_HELD;
            case SENT_TO_BILLER:
                return SENT_TO_BILLER;
            case COMPLETED:
                return COMPLETED;
            case FAILED:
                return FAILED;
            case UNKNOWN:
                return UNKNOWN;
            case REJECTED:
                return REJECTED;
            case REFUNDED:
                return REFUNDED;
            default:
                throw new IllegalArgumentException("Unknown payment status " + status);
        }
    }

    public PaymentStatus status() {
        return status;
    }

    /** True when the payment ended: another change is refused and no money moves again. */
    public boolean isFinal() {
        return finalState;
    }

    /** The states this state may become. */
    public Set<PaymentStatus> allowedNext() {
        return next;
    }

    public boolean canMoveTo(PaymentStatus target) {
        return next.contains(target);
    }
}
