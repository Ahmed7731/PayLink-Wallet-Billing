package com.paylink.common.events.broker;

/**
 * Sends one message to the broker. The only class that talks to the RabbitMQ library is RabbitBrokerSender,
 * so everything else can be tested without a broker.
 */
public interface BrokerSender {

    void send(String exchange, String routingKey, Object payload);
}
