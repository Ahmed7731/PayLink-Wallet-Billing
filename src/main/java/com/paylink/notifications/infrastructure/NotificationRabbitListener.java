package com.paylink.notifications.infrastructure;

import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.broker.BrokerTopology;
import com.paylink.notifications.domain.PaymentEvent;
import com.paylink.notifications.domain.PaymentEventPublisher;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Translates committed payment events from RabbitMQ to the Notifications observer. */
@Component
@RabbitListener(queues = BrokerTopology.NOTIFICATIONS_QUEUE)
public class NotificationRabbitListener {

    private final PaymentEventPublisher publisher;

    public NotificationRabbitListener(PaymentEventPublisher publisher) {
        this.publisher = publisher;
    }

    @RabbitHandler
    public void completed(PaymentCompleted event) {
        publisher.publishForBroker(PaymentEvent.completed(event.paymentId(), event.accountId(),
                event.billAmount().amount(), event.totalAmount().amount()));
    }

    @RabbitHandler
    public void failed(PaymentFailed event) {
        publisher.publishForBroker(PaymentEvent.failed(event.paymentId(), event.accountId(),
                event.billAmount().amount(), event.totalAmount().amount(), event.reason()));
    }

    @RabbitHandler(isDefault = true)
    public void ignoreOtherPaymentStates(Object event) {
        // A-30: Unknown and Refunded do not trigger SMS or push.
    }
}
