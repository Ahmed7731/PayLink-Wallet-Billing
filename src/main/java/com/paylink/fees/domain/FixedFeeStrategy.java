package com.paylink.fees.domain;

import com.paylink.common.Money;

/**
 * A fee that does not depend on the amount: 2.50 EGP for electricity and water (section 2.6 of the brief).
 */
public class FixedFeeStrategy implements FeeStrategy {

    @Override
    public FeeStrategyType type() {
        return FeeStrategyType.FIXED;
    }

    @Override
    public Money fee(Money billAmount, FeeRule rule) {
        if (rule.fixedFee() == null) {
            throw new IllegalStateException("The fixed fee rule " + rule.id() + " has no fixed_fee value");
        }
        return rule.fixedFee();
    }
}
