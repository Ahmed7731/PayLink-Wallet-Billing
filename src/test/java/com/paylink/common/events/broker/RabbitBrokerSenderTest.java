package com.paylink.common.events.broker;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.common.events.broker.RabbitBrokerSender;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class RabbitBrokerSenderTest {

    @Test
    void senderDelegatesConvertAndSendToRabbitTemplate() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        RabbitBrokerSender sender = new RabbitBrokerSender(rabbitTemplate);

        Object payload = new Object();
        sender.send("paylink.events", "PaymentCompleted", payload);

        verify(rabbitTemplate).convertAndSend("paylink.events", "PaymentCompleted", payload);
    }
}