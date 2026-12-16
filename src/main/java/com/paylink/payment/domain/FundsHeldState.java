package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/**
 * The total is held in the wallet. The only way forward is to send the payment to the biller; a payment that
 * cannot be sent has to be released through the failure path, so the money is never left behind.
 */
public class FundsHeldState extends PaymentState {

    public FundsHeldState() {
        super(PaymentStatus.FUNDS_HELD, false, PaymentStatus.SENT_TO_BILLER);
    }
}
