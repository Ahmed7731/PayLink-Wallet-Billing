package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/**
 * The payment exists but nothing was checked yet. It becomes FundsHeld when the checks pass and the money is
 * held, or Rejected when a check fails or the wallet is too small.
 */
public class InitiatedState extends PaymentState {

    public InitiatedState() {
        super(PaymentStatus.INITIATED, false, PaymentStatus.FUNDS_HELD, PaymentStatus.REJECTED);
    }
}
