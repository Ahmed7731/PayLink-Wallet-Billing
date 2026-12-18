package com.paylink.payment;

import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.WalletService;
import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.config.ConfigProvider;
import com.paylink.common.events.EventPublisher;
import com.paylink.fees.api.FeeService;
import com.paylink.fraud.api.FraudCheckService;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.BillerGateway;
import com.paylink.payment.application.PaymentEventPublisher;
import com.paylink.payment.application.PaymentServiceImpl;
import com.paylink.payment.application.PaymentStore;
import com.paylink.payment.infrastructure.MockBillerGateway;
import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Connects the payment flow to the modules it calls: accounts (wallet), fraud, fees, the biller catalog and the
 * event publisher.
 */
@Configuration
public class PaymentConfiguration {

    @Bean
    public PaymentEventPublisher paymentEventPublisher(EventPublisher publisher, Clock clock) {
        return new PaymentEventPublisher(publisher, clock);
    }

    /** The mock billers of this phase. The real adapters of the Biller Integration module implement the same port. */
    @ConditionalOnMissingBean(BillerGateway.class)
    public BillerGateway billerGateway() {
        return new MockBillerGateway();
    }

    @Bean
    public PaymentService paymentService(PaymentStore store, BillerCatalogService catalog, FeeService fees,
                                         WalletService wallets, AccountService accounts, FraudCheckService fraud,
                                         BillerGateway billers, PaymentEventPublisher events, AuditRecorder audit,
                                         ConfigProvider config, Clock clock) {
        return new PaymentServiceImpl(store, catalog, fees, wallets, accounts, fraud, billers, events, audit, config,
                clock);
    }
}
