package com.paylink.fees.domain;

import com.paylink.common.Money;

/**
 * A fee with two prices around a threshold: 2.00 EGP up to 200.00 EGP and 4.00 EGP above it (section 2.6).
 * The threshold amount itself uses the lower fee, as the story FR-16 says ("200.00 or less").
 */
public class TieredFeeStrategy implements FeeStrategy {

    @Override
    public FeeStrategyType type() {
        return FeeStrategyType.TIERED;
    }

    @Override
    public Money fee(Money billAmount, FeeRule rule) {
        if (rule.tierThreshold() == null || rule.lowFee() == null || rule.highFee() == null) {
            throw new IllegalStateException("The tiered fee rule " + rule.id() + " is incomplete");
        }
        return billAmount.isGreaterThan(rule.tierThreshold()) ? rule.highFee() : rule.lowFee();
    }
}
