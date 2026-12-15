package com.paylink.common.events;

import java.time.Instant;

/**
 * Something that happened in the system. Other modules listen to events instead of being called directly.
 * The event type is used as the routing key when the events travel through the message broker.
 */
public interface DomainEvent {

    Instant occurredAt();

    default String eventType() {
        return getClass().getSimpleName();
    }
}
