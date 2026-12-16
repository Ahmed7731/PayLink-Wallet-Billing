package com.paylink.fees;

import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fees.api.FeeService;
import com.paylink.fees.application.FeeRuleResolver;
import com.paylink.fees.application.FeeServiceImpl;
import com.paylink.fees.application.FeeStore;
import com.paylink.fees.domain.FeeStrategyFactory;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Connects the plain Java services of the fees module to their storage and configuration.
 */
@Configuration
public class FeesConfiguration {

    @Bean
    public FeeStrategyFactory feeStrategyFactory() {
        return new FeeStrategyFactory();
    }

    @Bean
    public FeeRuleResolver feeRuleResolver(FeeStore store, ConfigProvider config) {
        return new FeeRuleResolver(store, config);
    }

    @Bean
    public FeeService feeService(FeeStore store, FeeRuleResolver rules, FeeStrategyFactory strategies,
                                 ConfigProvider config, AuditRecorder audit, Clock clock) {
        return new FeeServiceImpl(store, rules, strategies, config, audit, clock);
    }
}
