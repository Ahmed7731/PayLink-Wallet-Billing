package com.paylink.fraud;

import com.paylink.accounts.api.AccountService;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fraud.api.FraudCheckService;
import com.paylink.fraud.application.FraudCheckServiceImpl;
import com.paylink.fraud.application.PaymentActivity;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Connects the fraud rules to their data.
 */
@Configuration
public class FraudConfiguration {

    @Bean
    public FraudCheckService fraudCheckService(AccountService accounts, ConfigProvider config,
                                               PaymentActivity activity, Clock clock) {
        return new FraudCheckServiceImpl(accounts, config, activity, clock);
    }
}
