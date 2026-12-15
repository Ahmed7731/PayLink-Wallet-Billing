package com.paylink.fraud.application;

import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.VerificationLevel;
import com.paylink.common.Money;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Rejects a payment when the bill amounts of today plus this payment are above the daily limit
 * (5,000 EGP for BASIC accounts, 30,000 EGP for VERIFIED accounts). A day is a calendar day in Cairo.
 * A total exactly equal to the limit is allowed.
 */
public class DailyLimitRule extends FraudCheckHandler {

    static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private final AccountService accounts;
    private final ConfigProvider config;
    private final PaymentActivity activity;
    private final Clock clock;

    public DailyLimitRule(AccountService accounts, ConfigProvider config, PaymentActivity activity, Clock clock) {
        this.accounts = accounts;
        this.config = config;
        this.activity = activity;
        this.clock = clock;
    }

    @Override
    protected FraudResult evaluate(FraudContext context) {
        VerificationLevel level = accounts.getAccount(context.accountId()).verificationLevel();
        String key = level == VerificationLevel.VERIFIED ? "limit.daily.verified" : "limit.daily.basic";
        Money limit = config.getMoney(key);

        LocalDate today = LocalDate.ofInstant(clock.instant(), CAIRO);
        Instant from = today.atStartOfDay(CAIRO).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(CAIRO).toInstant();
        Money used = activity.countedAmount(context.accountId(), from, to, context.paymentId());

        if (used.add(context.billAmount()).isGreaterThan(limit)) {
            return FraudResult.rejected("DAILY_LIMIT_EXCEEDED", "The daily limit of " + limit
                    + " would be exceeded (already used today: " + used + ")");
        }
        return FraudResult.ok();
    }
}
