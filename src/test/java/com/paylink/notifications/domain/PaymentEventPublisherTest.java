package com.paylink.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentEventPublisherTest {

    private final PaymentEventPublisher publisher = new PaymentEventPublisher();
    private final PaymentEvent event = PaymentEvent.completed(
            UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("10.00"), new BigDecimal("12.50"));

    @Test
    void everyObserverReceivesTheEvent() {
        List<PaymentEvent> first = new ArrayList<>();
        List<PaymentEvent> second = new ArrayList<>();
        publisher.subscribe(first::add);
        publisher.subscribe(second::add);

        publisher.publish(event);

        assertEquals(1, first.size());
        assertEquals(1, second.size());
    }

    @Test
    void aFailingObserverDoesNotStopTheOthersOrReachThePublisher() {
        List<PaymentEvent> received = new ArrayList<>();
        publisher.subscribe(e -> {
            throw new IllegalStateException("observer bug");
        });
        publisher.subscribe(received::add);

        publisher.publish(event);

        assertEquals(1, received.size());
    }

    @Test
    void anUnsubscribedObserverGetsNothing() {
        List<PaymentEvent> received = new ArrayList<>();
        PaymentObserver observer = received::add;
        publisher.subscribe(observer);
        publisher.unsubscribe(observer);

        publisher.publish(event);

        assertEquals(0, received.size());
    }
}
