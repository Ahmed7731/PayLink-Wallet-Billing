package com.paylink.fraud.application;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * What the fraud rules need to know about earlier payments of an account.
 * The payment with excludePaymentId (the one being checked) is never counted.
 */
public interface PaymentActivity {

    /**
     * Sum of the bill amounts of the payments created between from (included) and to (excluded) that use the
     * daily allowance: FUNDS_HELD, SENT_TO_BILLER, UNKNOWN and COMPLETED (decision A-22).
     */
    Money countedAmount(UUID accountId, Instant from, Instant to, UUID excludePaymentId);

    /** Number of payments started since the given time, whatever their state. */
    int paymentsStartedSince(UUID accountId, Instant since, UUID excludePaymentId);
}
