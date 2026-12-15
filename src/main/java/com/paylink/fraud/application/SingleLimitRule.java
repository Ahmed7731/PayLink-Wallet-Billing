package com.paylink.fraud.application;

import com.paylink.common.Money;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;

/** Rejects a payment below the minimum or above the maximum of a single payment (5 and 10,000 EGP). */
public class SingleLimitRule extends FraudCheckHandler {

    private final ConfigProvider config;

    public SingleLimitRule(ConfigProvider config) {
        this.config = config;
    }

    @Override
    protected FraudResult evaluate(FraudContext context) {
        Money min = config.getMoney("limit.single.min");
        Money max = config.getMoney("limit.single.max");
        if (context.billAmount().isLessThan(min)) {
            return FraudResult.rejected("AMOUNT_TOO_LOW", "The minimum payment is " + min);
        }
        if (context.billAmount().isGreaterThan(max)) {
            return FraudResult.rejected("AMOUNT_TOO_HIGH", "The maximum payment is " + max);
        }
        return FraudResult.ok();
    }
}
