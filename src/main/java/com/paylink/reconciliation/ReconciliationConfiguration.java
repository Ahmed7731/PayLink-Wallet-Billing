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
import java.util.Map;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/** Wires the Reconciliation module and the RabbitMQ topology used for settlement files (ADR 0004). */
@Configuration
public class ReconciliationConfiguration {

    public static final String EVENTS_EXCHANGE = "paylink.events";
    public static final String DLX_EXCHANGE = "paylink.events.dlx";
    public static final String SETTLEMENT_ROUTING_KEY = "settlement.file.received";
    public static final String RECONCILIATION_QUEUE = "reconciliation.settlement-file";
    public static final String RECONCILIATION_DLQ = "reconciliation.settlement-file.dlq";
    public static final String RECONCILIATION_DLK = "reconciliation.settlement-file.dead";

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

    @Bean
    public MessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public Declarables reconciliationRabbitDeclarables() {
        TopicExchange eventsExchange = new TopicExchange(EVENTS_EXCHANGE, true, false);
        TopicExchange dlxExchange = new TopicExchange(DLX_EXCHANGE, true, false);

        Queue queue = new Queue(RECONCILIATION_QUEUE, true, false, false,
                Map.of(
                        "x-dead-letter-exchange", DLX_EXCHANGE,
                        "x-dead-letter-routing-key", RECONCILIATION_DLK));
        Queue dlq = new Queue(RECONCILIATION_DLQ, true);

        Binding mainBinding = BindingBuilder.bind(queue).to(eventsExchange)
                .with(SETTLEMENT_ROUTING_KEY);
        Binding dlqBinding = BindingBuilder.bind(dlq).to(dlxExchange)
                .with(RECONCILIATION_DLK);

        return new Declarables(eventsExchange, dlxExchange, queue, dlq, mainBinding, dlqBinding);
    }
}