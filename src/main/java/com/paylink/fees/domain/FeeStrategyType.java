package com.paylink.fees.domain;

/** The three fee rules the brief defines. The column fee_rule.strategy_type stores these names. */
public enum FeeStrategyType {
    FIXED,
    PERCENTAGE,
    TIERED
}
