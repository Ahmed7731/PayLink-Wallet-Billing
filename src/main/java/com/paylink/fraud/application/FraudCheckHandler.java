package com.paylink.fraud.application;

import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;

/**
 * One rule in the chain of fraud checks (Chain of Responsibility). A rule either rejects the payment or
 * passes it to the next rule. The payment is accepted when the end of the chain is reached.
 */
public abstract class FraudCheckHandler {

    private FraudCheckHandler next;

    /** Sets the next rule and returns it, so that a chain can be written as a.setNext(b).setNext(c). */
    public FraudCheckHandler setNext(FraudCheckHandler nextHandler) {
        this.next = nextHandler;
        return nextHandler;
    }

    public final FraudResult check(FraudContext context) {
        FraudResult result = evaluate(context);
        if (!result.passed() || next == null) {
            return result;
        }
        return next.check(context);
    }

    /** The rule itself: return FraudResult.ok() to continue or FraudResult.rejected(...) to stop. */
    protected abstract FraudResult evaluate(FraudContext context);
}
