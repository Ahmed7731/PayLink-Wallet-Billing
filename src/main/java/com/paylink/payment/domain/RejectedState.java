package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/**
 * A check refused the payment before it was sent, for example a limit, a blocked account or a wallet that is too
 * small. No money is held and the biller is never called. This state is final.
 */
public class RejectedState extends PaymentState {

    public RejectedState() {
        super(PaymentStatus.REJECTED, true);
    }
}
