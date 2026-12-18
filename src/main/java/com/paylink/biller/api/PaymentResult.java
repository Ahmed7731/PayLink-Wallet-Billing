package com.paylink.biller.api;

/** Normalized result of a payment or status query call. */
public record PaymentResult(BillerOutcome outcome, String billerReference, String reason, String errorCode) {

    public PaymentResult {
        if (outcome == null) {
            throw new IllegalArgumentException("outcome is required");
        }
    }

    public static PaymentResult confirmed(String billerReference) {
        return new PaymentResult(BillerOutcome.CONFIRMED, billerReference, null, null);
    }

    public static PaymentResult refused(String billerReference, String errorCode, String reason) {
        return new PaymentResult(BillerOutcome.REFUSED, billerReference, reason, errorCode);
    }

    public static PaymentResult accepted(String billerReference) {
        return new PaymentResult(BillerOutcome.ACCEPTED, billerReference, null, null);
    }

    public static PaymentResult unknown(String billerReference) {
        return new PaymentResult(BillerOutcome.UNKNOWN, billerReference, null, null);
    }
}