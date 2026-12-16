package com.paylink.fees.domain;

import com.paylink.common.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A fee that is a share of the amount, with a minimum: 1.5% of a mobile top-up with a minimum of 1.00 EGP
 * (section 2.6 of the brief).
 *
 * The percentage is rounded to two decimal places first and the minimum is applied after that (decision D-06).
 */
public class PercentageFeeStrategy implements FeeStrategy {

    private static final int SCALE = 2;

    @Override
    public FeeStrategyType type() {
        return FeeStrategyType.PERCENTAGE;
    }

    @Override
    public Money fee(Money billAmount, FeeRule rule) {
        BigDecimal rate = rule.percentRate();
        if (rate == null) {
            throw new IllegalStateException("The percentage fee rule " + rule.id() + " has no percent_rate value");
        }
        Money calculated = new Money(billAmount.amount().multiply(rate).setScale(SCALE, RoundingMode.HALF_UP));
        if (rule.minFee() != null && calculated.isLessThan(rule.minFee())) {
            return rule.minFee();
        }
        return calculated;
    }
}
