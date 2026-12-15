package com.paylink.fraud.application;

import com.paylink.accounts.api.AccountService;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fraud.api.FraudCheckService;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;
import java.time.Clock;

/**
 * Builds the chain of rules: blocked account, single-payment limits, daily limit, velocity.
 * The cheap checks come first. The velocity rule is last, because it blocks the account.
 */
public class FraudCheckServiceImpl implements FraudCheckService {

    private final FraudCheckHandler chain;

    public FraudCheckServiceImpl(AccountService accounts, ConfigProvider config, PaymentActivity activity,
                                 Clock clock) {
        FraudCheckHandler first = new BlockedAccountRule(accounts);
        first.setNext(new SingleLimitRule(config))
                .setNext(new DailyLimitRule(accounts, config, activity, clock))
                .setNext(new VelocityRule(accounts, config, activity, clock));
        this.chain = first;
    }

    @Override
    public FraudResult check(FraudContext context) {
        return chain.check(context);
    }
}
