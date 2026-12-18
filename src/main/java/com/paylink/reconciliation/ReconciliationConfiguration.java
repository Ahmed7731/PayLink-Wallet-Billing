package com.paylink.reconciliation;

import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.events.EventPublisher;
import com.paylink.payment.api.PaymentService;
import com.paylink.reconciliation.api.ReconciliationService;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.application.ReconciliationStore;
import com.paylink.reconciliation.application.SettlementFileParser;
import com.paylink.reconciliation.infrastructure.JdbcReconciliationStore;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Wires the Reconciliation module (RabbitMQ topology lives in BrokerConfiguration, ADR 0004). */
@Configuration
public class ReconciliationConfiguration {

    @Bean
    public ReconciliationStore reconciliationStore(JdbcTemplate jdbc,
                                                   PlatformTransactionManager transactionManager) {
        return new JdbcReconciliationStore(jdbc, transactionManager);
    }

    @Bean
    public SettlementFileParser settlementFileParser() {
        return new SettlementFileParser();
    }

    @Bean
    public ReconciliationService reconciliationService(
            ReconciliationStore reconciliationStore,
            PaymentService paymentService,
            EventPublisher events,
            AuditRecorder audit,
            Clock clock) {
        return new ReconciliationServiceImpl(reconciliationStore, paymentService, events, audit, clock);
    }
}