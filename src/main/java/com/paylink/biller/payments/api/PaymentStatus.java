package com.paylink.biller.payments.api;

/** Payment life cycle states of brief section 2.5. */
public enum PaymentStatus {
    INITIATED,
    FUNDS_HELD,
    SENT_TO_BILLER,
    COMPLETED,
    FAILED,
    UNKNOWN,
    REJECTED,
    REFUNDED;

    public boolean isFinal() {
        return this == COMPLETED || this == REJECTED || this == REFUNDED;
    }
}