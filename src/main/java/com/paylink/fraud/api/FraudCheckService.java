package com.paylink.fraud.api;

/**
 * Public interface of the fraud checks (FR-18, FR-19, FR-21). The payment module calls it once, before it
 * holds the money. Call it inside WalletService.runLocked so that two payments of the same customer cannot
 * pass the daily limit at the same time.
 */
public interface FraudCheckService {

    FraudResult check(FraudContext context);
}
