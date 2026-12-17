package com.paylink.reconciliation.infrastructure.broker;

import com.paylink.common.events.SettlementFileReceived;
import com.paylink.reconciliation.ReconciliationConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Forwards the in-process SettlementFileReceived event to RabbitMQ after the ingest transaction commits
 * (ADR 0004: events are sent only after commit). fallbackExecution keeps direct unit calls working when there
 * is no active transaction.
 */
@Component
public class SettlementFileRabbitForwarder {

    private static final Logger log = LoggerFactory.getLogger(SettlementFileRabbitForwarder.class);

    private final RabbitTemplate rabbitTemplate;

    public SettlementFileRabbitForwarder(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSettlementFileReceived(SettlementFileReceived event) {
        try {
            rabbitTemplate.convertAndSend(
                    ReconciliationConfiguration.EVENTS_EXCHANGE,
                    ReconciliationConfiguration.SETTLEMENT_ROUTING_KEY,
                    event);
        } catch (RuntimeException e) {
            log.warn("Could not publish SettlementFileReceived to broker for file {}: {}",
                    event.settlementFileId(), e.getMessage());
        }
    }
}