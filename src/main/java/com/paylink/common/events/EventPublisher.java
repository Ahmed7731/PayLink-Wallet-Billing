package com.paylink.common.events;

/**
 * The only way a module announces an event. Today the events stay inside the application.
 * Later a broker implementation of this interface sends them to the message broker.
 */
public interface EventPublisher {

    void publish(DomainEvent event);
}
