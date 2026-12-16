package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/**
 * The biller did not give a final answer in time. The money stays held until a callback, a status query or the
 * reconciliation says what happened. A timeout alone never releases the money (FR-13).
 */
public class UnknownState extends PaymentState {

    public UnknownState() {
        super(PaymentStatus.UNKNOWN, false, PaymentStatus.COMPLETED, PaymentStatus.FAILED);
    }
}
