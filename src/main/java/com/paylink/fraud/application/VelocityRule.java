package com.paylink.fraud.application;

import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.BlockSource;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * More than 5 payments in 60 seconds from one account is blocked for 10 minutes (FR-19).
 * This rule has a side effect: it blocks the account. The payment module must save the payment as Rejected
 * and not throw an exception, otherwise the block is rolled back with the transaction.
 */
public class VelocityRule extends FraudCheckHandler {

    private final AccountService accounts;
    private final ConfigProvider config;
    private final PaymentActivity activity;
    private final Clock clock;

    public VelocityRule(AccountService accounts, ConfigProvider config, PaymentActivity activity, Clock clock) {
        this.accounts = accounts;
        this.config = config;
        this.activity = activity;
        this.clock = clock;
    }

    @Override
    protected FraudResult evaluate(FraudContext context) {
        int maxPayments = config.getInt("velocity.max_payments");
        int windowSeconds = config.getInt("velocity.window_seconds");
        int blockMinutes = config.getInt("velocity.block_minutes");

        Instant now = clock.instant();
        Instant since = now.minusSeconds(windowSeconds);
        int started = activity.paymentsStartedSince(context.accountId(), since, context.paymentId());

        if (started >= maxPayments) {
            accounts.blockAccount(context.accountId(), BlockSource.VELOCITY_RULE,
                    "More than " + maxPayments + " payments in " + windowSeconds + " seconds",
                    now.plus(Duration.ofMinutes(blockMinutes)), "fraud-rule");
            return FraudResult.rejected("VELOCITY_LIMIT", "Too many payments in a short time. "
                    + "Your account is blocked for " + blockMinutes + " minutes.");
        }
        return FraudResult.ok();
    }
}
