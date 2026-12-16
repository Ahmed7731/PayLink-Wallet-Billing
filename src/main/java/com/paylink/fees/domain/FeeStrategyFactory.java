package com.paylink.fees.domain;

/**
 * The only place that knows which strategy belongs to which rule. A new pricing rule adds one case here.
 */
public class FeeStrategyFactory {

    private final FeeStrategy fixed = new FixedFeeStrategy();
    private final FeeStrategy percentage = new PercentageFeeStrategy();
    private final FeeStrategy tiered = new TieredFeeStrategy();
    private final FeeStrategy promotion = new PromotionFeeStrategy();

    public FeeStrategy forRule(FeeRule rule) {
        switch (rule.strategyType()) {
            case FIXED:
                return fixed;
            case PERCENTAGE:
                return percentage;
            case TIERED:
                return tiered;
            default:
                throw new IllegalStateException("Unknown fee strategy " + rule.strategyType());
        }
    }

    public FeeStrategy forPromotion() {
        return promotion;
    }
}
