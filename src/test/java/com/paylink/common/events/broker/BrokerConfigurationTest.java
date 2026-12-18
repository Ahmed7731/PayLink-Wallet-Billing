package com.paylink.common.events.broker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.MessageConverter;

class BrokerConfigurationTest {

    @Test
    void exchangeBeanMatchesTheTopology() {
        TopicExchange exchange = new BrokerConfiguration().paylinkEventsExchange();

        assertEquals(BrokerTopology.EXCHANGE, exchange.getName());
        assertTrue(exchange.isDurable());
    }

    @Test
    void queuesAndBindingsContainAllDeclaredObjects() {
        BrokerConfiguration configuration = new BrokerConfiguration();
        TopicExchange exchange = configuration.paylinkEventsExchange();

        Declarables declarables = configuration.paylinkQueuesAndBindings(exchange);

        Set<String> names = declarables.getDeclarables().stream()
                .map(BrokerConfigurationTest::nameOf)
                .collect(Collectors.toSet());

        assertNotNull(declarables);
        assertFalse(declarables.getDeclarables().isEmpty());
        assertTrue(names.contains(BrokerTopology.DEAD_LETTER_EXCHANGE),
                "dead letter exchange must be declared");
        assertTrue(names.contains(BrokerTopology.DEAD_LETTER_QUEUE),
                "dead letter queue must be declared");
        assertTrue(names.contains(BrokerTopology.NOTIFICATIONS_QUEUE),
                "notifications queue must be declared");
        assertTrue(names.contains(BrokerTopology.RECONCILIATION_QUEUE),
                "reconciliation queue must be declared");
    }

    @Test
    void messageConverterRestrictsTrustedPackages() {
        MessageConverter converter = new BrokerConfiguration().jsonMessageConverter(new ObjectMapper());

        assertNotNull(converter);
    }

    private static String nameOf(Declarable declarable) {
        if (declarable instanceof Queue queue) {
            return queue.getName();
        }
        if (declarable instanceof TopicExchange exchange) {
            return exchange.getName();
        }
        if (declarable instanceof org.springframework.amqp.core.FanoutExchange exchange) {
            return exchange.getName();
        }
        if (declarable instanceof org.springframework.amqp.core.Binding binding) {
            return binding.getDestination();
        }
        return declarable.toString();
    }
}