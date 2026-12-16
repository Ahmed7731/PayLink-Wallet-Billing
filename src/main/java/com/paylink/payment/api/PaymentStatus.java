package com.paylink.payment.api;

/**
 * The eight states of section 2.5 of the brief. The database column payment.status stores these names.
 *
 * INITIATED -> FUNDS_HELD -> SENT_TO_BILLER -> COMPLETED
 *                                          -> FAILED -> REFUNDED
 *                                          -> UNKNOWN -> COMPLETED or FAILED
 * INITIATED -> REJECTED
 */
public enum PaymentStatus {
    INITIATED,
    FUNDS_HELD,
    SENT_TO_BILLER,
    COMPLETED,
    FAILED,
    UNKNOWN,
    REJECTED,
    REFUNDED
}
