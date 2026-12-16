package com.paylink.common.events.broker;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Sends messages with the RabbitTemplate of Spring Boot. The payload is written as JSON. */
@Component
public class RabbitBrokerSender implements BrokerSender {

    private final RabbitTemplate rabbit;

    public RabbitBrokerSender(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    @Override
    public void send(String exchange, String routingKey, Object payload) {
        rabbit.convertAndSend(exchange, routingKey, payload);
    }
}
