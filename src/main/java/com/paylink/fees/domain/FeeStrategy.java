package com.paylink.fees.domain;

import com.paylink.common.Money;

/**
 * One way to calculate a service fee (Strategy pattern). A new pricing rule is a new implementation of this
 * interface and one line in the factory, so the rest of the module does not change.
 */
public interface FeeStrategy {

    FeeStrategyType type();

    /** The fee of one bill amount. The answer is never negative and always has two decimal places. */
    Money fee(Money billAmount, FeeRule rule);
}
