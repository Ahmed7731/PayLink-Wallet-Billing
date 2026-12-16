package com.paylink.payment.application;

import com.paylink.common.Money;

/**
 * The answer of a biller to a bill inquiry. found is false when the biller does not know the meter or phone number;
 * the customer then gets a clear reason and no payment can start (FR-8 scenario 4).
 */
public record InquiryAnswer(boolean found, Money billAmount, String reason) {

    public static InquiryAnswer found(Money billAmount) {
        return new InquiryAnswer(true, billAmount, null);
    }

    public static InquiryAnswer notFound(String reason) {
        return new InquiryAnswer(false, null, reason);
    }
}
