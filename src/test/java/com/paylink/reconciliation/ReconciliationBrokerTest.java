package com.paylink.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.common.events.SettlementFileReceived;
import com.paylink.reconciliation.ReconciliationConfiguration;
import com.paylink.reconciliation.api.ReconciliationService;
import com.paylink.reconciliation.infrastructure.broker.ReconciliationRabbitListener;
import com.paylink.reconciliation.infrastructure.broker.SettlementFileRabbitForwarder;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class ReconciliationBrokerTest {

    @Test
    void forwarderSendsSettlementFileReceivedToRabbitMq() {
        RabbitTemplate template = mock(RabbitTemplate.class);
        SettlementFileRabbitForwarder forwarder = new SettlementFileRabbitForwarder(template);
        SettlementFileReceived event = new SettlementFileReceived(77L, 1L,
                LocalDate.of(2026, 12, 15), Instant.now());

        forwarder.onSettlementFileReceived(event);

        verify(template).convertAndSend(
                eq(ReconciliationConfiguration.EVENTS_EXCHANGE),
                eq(ReconciliationConfiguration.SETTLEMENT_ROUTING_KEY),
                eq(event));
    }

    @Test
    void listenerCallsReconcileForReceivedFile() {
        ReconciliationService service = mock(ReconciliationService.class);
        ReconciliationRabbitListener listener = new ReconciliationRabbitListener(service);
        SettlementFileReceived event = new SettlementFileReceived(88L, 1L,
                LocalDate.of(2026, 12, 15), Instant.now());

        listener.onSettlementFileReceived(event);

        verify(service).reconcile(88L);
    }
}