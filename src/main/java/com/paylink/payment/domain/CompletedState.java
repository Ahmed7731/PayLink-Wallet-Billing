package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/**
 * The biller confirmed the payment and the hold was captured. This state is final: a refund of a completed
 * payment is a separate request and does not change the payment (decision A-24).
 */
public class CompletedState extends PaymentState {

    public CompletedState() {
        super(PaymentStatus.COMPLETED, true);
    }
}
