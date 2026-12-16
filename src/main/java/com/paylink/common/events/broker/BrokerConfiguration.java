package com.paylink.common.events.broker;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declares the exchange, the queues and the dead-letter queue when the application starts (ADR 0004).
 * A queue that a listener rejects after its retries sends the message to the dead-letter exchange.
 */
@Configuration
public class BrokerConfiguration {

    @Bean
    public TopicExchange paylinkEventsExchange() {
        return new TopicExchange(BrokerTopology.EXCHANGE, true, false);
    }

    @Bean
    public Declarables paylinkQueuesAndBindings(TopicExchange paylinkEventsExchange) {
        FanoutExchange deadLetterExchange = new FanoutExchange(BrokerTopology.DEAD_LETTER_EXCHANGE, true, false);
        Queue deadLetters = QueueBuilder.durable(BrokerTopology.DEAD_LETTER_QUEUE).build();
        Queue notifications = QueueBuilder.durable(BrokerTopology.NOTIFICATIONS_QUEUE)
                .deadLetterExchange(BrokerTopology.DEAD_LETTER_EXCHANGE).build();
        Queue reconciliation = QueueBuilder.durable(BrokerTopology.RECONCILIATION_QUEUE)
                .deadLetterExchange(BrokerTopology.DEAD_LETTER_EXCHANGE).build();

        List<Declarable> all = new ArrayList<>();
        all.add(deadLetterExchange);
        all.add(deadLetters);
        all.add(notifications);
        all.add(reconciliation);
        all.add(BindingBuilder.bind(deadLetters).to(deadLetterExchange));
        for (String eventType : BrokerTopology.NOTIFICATION_EVENTS) {
            Binding binding = BindingBuilder.bind(notifications).to(paylinkEventsExchange).with(eventType);
            all.add(binding);
        }
        for (String eventType : BrokerTopology.RECONCILIATION_EVENTS) {
            Binding binding = BindingBuilder.bind(reconciliation).to(paylinkEventsExchange).with(eventType);
            all.add(binding);
        }
        return new Declarables(all);
    }

    /** Events travel as JSON. Only our own event classes may be read back. */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper, "com.paylink.common.events");
    }
}
