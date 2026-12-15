package com.paylink.fraud.api;

/** The answer of the fraud check. When it is not passed, the payment becomes Rejected with this reason. */
public record FraudResult(boolean passed, String code, String reason) {

    public static FraudResult ok() {
        return new FraudResult(true, null, null);
    }

    public static FraudResult rejected(String code, String reason) {
        return new FraudResult(false, code, reason);
    }
}
