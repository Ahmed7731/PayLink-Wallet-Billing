package com.paylink.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.common.events.SettlementFileReceived;
import com.paylink.common.events.broker.BrokerSender;
import com.paylink.common.events.broker.BrokerTopology;
import com.paylink.common.events.broker.RabbitEventForwarder;
import com.paylink.reconciliation.api.ReconciliationService;
import com.paylink.reconciliation.infrastructure.broker.ReconciliationRabbitListener;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ReconciliationBrokerTest {

    @Test
    void forwarderSendsSettlementFileReceivedToRabbitMq() {
        BrokerSender sender = mock(BrokerSender.class);
        RabbitEventForwarder forwarder = new RabbitEventForwarder(sender);
        SettlementFileReceived event = new SettlementFileReceived(77L, 1L,
                LocalDate.of(2026, 12, 15), Instant.now());

        forwarder.forward(event);

        ArgumentCaptor<String> exchangeCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> routingKeyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);

        verify(sender).send(exchangeCaptor.capture(), routingKeyCaptor.capture(), payloadCaptor.capture());

        assertEquals(BrokerTopology.EXCHANGE, exchangeCaptor.getValue());
        assertEquals(SettlementFileReceived.class.getSimpleName(), routingKeyCaptor.getValue());
        assertEquals(event, payloadCaptor.getValue());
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