package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/**
 * The biller refused the payment. The hold is released and the payment becomes Refunded; nothing else may happen.
 */
public class FailedState extends PaymentState {

    public FailedState() {
        super(PaymentStatus.FAILED, false, PaymentStatus.REFUNDED);
    }
}
