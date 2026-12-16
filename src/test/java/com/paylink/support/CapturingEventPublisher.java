package com.paylink.support;

import com.paylink.common.events.DomainEvent;
import com.paylink.common.events.EventPublisher;
import java.util.ArrayList;
import java.util.List;

/** Keeps the published events in a list, so a test can check which events a payment sent and in what order. */
public class CapturingEventPublisher implements EventPublisher {

    private final List<DomainEvent> published = new ArrayList<>();

    @Override
    public synchronized void publish(DomainEvent event) {
        published.add(event);
    }

    public synchronized List<DomainEvent> events() {
        return List.copyOf(published);
    }

    public synchronized List<String> types() {
        return published.stream().map(DomainEvent::eventType).toList();
    }
}
