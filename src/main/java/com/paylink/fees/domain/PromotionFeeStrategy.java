package com.paylink.fees.domain;

import com.paylink.common.Money;

/**
 * The fee during a promotion: 0.00 EGP for the chosen biller (section 2.6 of the brief).
 * It is a strategy of its own, so the promotion needs no change in the other three rules.
 */
public class PromotionFeeStrategy implements FeeStrategy {

    @Override
    public FeeStrategyType type() {
        return FeeStrategyType.FIXED;
    }

    @Override
    public Money fee(Money billAmount, FeeRule rule) {
        return Money.ZERO;
    }
}
