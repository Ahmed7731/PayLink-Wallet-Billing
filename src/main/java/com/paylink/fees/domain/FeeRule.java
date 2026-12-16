package com.paylink.fees.domain;

import com.paylink.common.Money;
import java.math.BigDecimal;

/**
 * The fee rule of one service, stored in the table fee_rule. Only the values of the strategy type are used:
 * FIXED uses fixedFee, PERCENTAGE uses percentRate and minFee, TIERED uses tierThreshold, lowFee and highFee.
 */
public record FeeRule(long id, long billerServiceId, FeeStrategyType strategyType, Money fixedFee,
                      BigDecimal percentRate, Money minFee, Money tierThreshold, Money lowFee, Money highFee) {
}
