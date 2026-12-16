package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;

/**
 * The payment was sent. The biller either confirms it, refuses it, or does not answer within the timeout,
 * which makes the payment Unknown and keeps the hold.
 */
public class SentToBillerState extends PaymentState {

    public SentToBillerState() {
        super(PaymentStatus.SENT_TO_BILLER, false, PaymentStatus.COMPLETED, PaymentStatus.FAILED,
                PaymentStatus.UNKNOWN);
    }
}
