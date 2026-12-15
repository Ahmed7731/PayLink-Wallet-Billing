package com.paylink.fraud.application;

import com.paylink.accounts.api.AccountService;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;

/** Rejects payments from a blocked account. */
public class BlockedAccountRule extends FraudCheckHandler {

    private final AccountService accounts;

    public BlockedAccountRule(AccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    protected FraudResult evaluate(FraudContext context) {
        if (accounts.isBlocked(context.accountId())) {
            return FraudResult.rejected("ACCOUNT_BLOCKED", "Your account is blocked. Please contact support.");
        }
        return FraudResult.ok();
    }
}
