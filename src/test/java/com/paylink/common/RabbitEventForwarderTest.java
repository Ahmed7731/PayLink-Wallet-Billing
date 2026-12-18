package com.paylink.common;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.SettlementFileReceived;
import com.paylink.common.events.broker.BrokerSender;
import com.paylink.common.events.broker.BrokerTopology;
import com.paylink.common.events.broker.RabbitEventForwarder;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RabbitEventForwarderTest {

    private record Sent(String exchange, String routingKey, Object payload) {
    }

    @Test
    void eventIsSentToTheEventsExchangeWithItsTypeAsRoutingKey() {
        List<Sent> sent = new ArrayList<>();
        RabbitEventForwarder forwarder = new RabbitEventForwarder(
                (exchange, routingKey, payload) -> sent.add(new Sent(exchange, routingKey, payload)));
        PaymentCompleted event = new PaymentCompleted(UUID.randomUUID(), "PL-1", UUID.randomUUID(),
                Money.of("350.00"), Money.of("352.50"), "ELECTROCO", Instant.parse("2026-12-10T10:00:00Z"));

        forwarder.forward(event);

        assertEquals("paylink.events", sent.getFirst().exchange());
        assertEquals("PaymentCompleted", sent.getFirst().routingKey());
        assertEquals(event, sent.getFirst().payload());
    }

    @Test
    void aBrokerFailureDoesNotBreakTheCaller() {
        BrokerSender broken = (exchange, routingKey, payload) -> {
            throw new IllegalStateException("broker is down");
        };
        RabbitEventForwarder forwarder = new RabbitEventForwarder(broken);
        PaymentFailed event = new PaymentFailed(UUID.randomUUID(), "PL-2", UUID.randomUUID(),
                Money.of("120.00"), Money.of("122.50"), "Biller refused",
                Instant.parse("2026-12-10T10:00:00Z"));

        assertDoesNotThrow(() -> forwarder.forward(event));
    }

    @Test
    void routingKeysMatchTheEventClassesAndTheDocumentation() {
        assertEquals(List.of("PaymentCompleted", "PaymentFailed", "PaymentUnknown", "PaymentRefunded"),
                BrokerTopology.NOTIFICATION_EVENTS);
        assertEquals(List.of("SettlementFileReceived"), BrokerTopology.RECONCILIATION_EVENTS);
        SettlementFileReceived settlement = new SettlementFileReceived(1L, 2L, LocalDate.of(2026, 12, 10),
                Instant.parse("2026-12-10T10:00:00Z"));
        assertTrue(BrokerTopology.RECONCILIATION_EVENTS.contains(settlement.eventType()));
    }

    @Test
    void queueNamesAreDistinct() {
        List<String> names = List.of(BrokerTopology.EXCHANGE, BrokerTopology.DEAD_LETTER_EXCHANGE,
                BrokerTopology.DEAD_LETTER_QUEUE, BrokerTopology.NOTIFICATIONS_QUEUE,
                BrokerTopology.RECONCILIATION_QUEUE);
        assertEquals(names.size(), names.stream().distinct().count());
    }
}
