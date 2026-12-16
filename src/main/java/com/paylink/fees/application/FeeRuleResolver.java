package com.paylink.fees.application;

import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.Money;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeStrategyType;
import java.math.BigDecimal;

/**
 * Finds the fee rule of a service. A service with a row in fee_rule uses that row. A service without one uses the
 * default rule of its service type, built from config_setting, so the prices of section 2.6 of the brief are
 * configuration values (FR-16, FR-24):
 *
 * <ul>
 *   <li>electricity and water: fixed fee.fixed.amount</li>
 *   <li>mobile: fee.percent.rate with the minimum fee.percent.min</li>
 *   <li>internet: fee.tier.low up to fee.tier.threshold, fee.tier.high above it</li>
 * </ul>
 */
public class FeeRuleResolver {

    private final FeeStore store;
    private final ConfigProvider config;

    public FeeRuleResolver(FeeStore store, ConfigProvider config) {
        this.store = store;
        this.config = config;
    }

    public FeeRule forService(long billerServiceId, ServiceType serviceType) {
        return store.findRuleForService(billerServiceId).orElseGet(() -> defaultRule(billerServiceId, serviceType));
    }

    /** The rule of a service type with the values of config_setting. */
    public FeeRule defaultRule(long billerServiceId, ServiceType serviceType) {
        switch (serviceType) {
            case MOBILE:
                return new FeeRule(0, billerServiceId, FeeStrategyType.PERCENTAGE, null, rate(), minFee(), null,
                        null, null);
            case INTERNET:
                return new FeeRule(0, billerServiceId, FeeStrategyType.TIERED, null, null, null,
                        config.getMoney("fee.tier.threshold"), config.getMoney("fee.tier.low"),
                        config.getMoney("fee.tier.high"));
            case ELECTRICITY:
            case WATER:
                return new FeeRule(0, billerServiceId, FeeStrategyType.FIXED, config.getMoney("fee.fixed.amount"),
                        null, null, null, null, null);
            default:
                throw new IllegalStateException("No default fee rule for the service type " + serviceType);
        }
    }

    private BigDecimal rate() {
        return new BigDecimal(config.get("fee.percent.rate").trim());
    }

    private Money minFee() {
        return config.getMoney("fee.percent.min");
    }
}
