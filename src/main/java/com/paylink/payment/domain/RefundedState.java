package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/** The hold of a failed payment went back to the wallet. This state is final. */
public class RefundedState extends PaymentState {

    public RefundedState() {
        super(PaymentStatus.REFUNDED, true);
    }
}
