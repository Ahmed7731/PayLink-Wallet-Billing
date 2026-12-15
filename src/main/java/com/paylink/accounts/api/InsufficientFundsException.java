package com.paylink.accounts.api;

import com.paylink.common.ApiException;
import com.paylink.common.Money;

/** The available balance is lower than the amount to hold. The payment becomes Rejected. */
public class InsufficientFundsException extends ApiException {

    public InsufficientFundsException(Money available, Money needed) {
        super(409, "INSUFFICIENT_FUNDS",
                "Insufficient funds: available " + available + ", needed " + needed);
    }
}
