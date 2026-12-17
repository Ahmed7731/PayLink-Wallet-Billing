package com.paylink.notifications.infrastructure;

import com.paylink.common.Money;
import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.PaymentRefunded;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.common.events.broker.BrokerTopology;
import com.paylink.notifications.domain.PaymentEvent;
import com.paylink.notifications.domain.PaymentEventPublisher;
import java.math.BigDecimal;
import java.util.logging.Logger;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;

/**
 * Consumes payment events from the RabbitMQ notifications queue and forwards
 * them to the module's Observer publisher (ADR 0004).
 */
@RabbitListener(queues = BrokerTopology.NOTIFICATIONS_QUEUE)
public class NotificationRabbitListener {

    private static final Logger LOG = Logger.getLogger(NotificationRabbitListener.class.getName());

    private final PaymentEventPublisher publisher;

    public NotificationRabbitListener(PaymentEventPublisher publisher) {
        this.publisher = publisher;
    }

    @RabbitHandler
    public void onPaymentCompleted(PaymentCompleted event) {
        BigDecimal total = event.totalAmount().amount();
        publisher.publish(PaymentEvent.completed(event.paymentId(), event.accountId(), total, total));
    }

    @RabbitHandler
    public void onPaymentFailed(PaymentFailed event) {
        String reason = event.reason();
        if (reason == null || reason.isBlank()) {
            reason = "Payment failed";
        }
        BigDecimal zero = Money.ZERO.amount();
        publisher.publish(PaymentEvent.failed(event.paymentId(), event.accountId(), zero, zero, reason));
    }

    @RabbitHandler
    public void onPaymentUnknown(PaymentUnknown event) {
        LOG.info("No customer notification for unknown payment " + event.paymentId());
    }

    @RabbitHandler
    public void onPaymentRefunded(PaymentRefunded event) {
        LOG.info("Received PaymentRefunded for payment " + event.paymentId());
    }

    @RabbitHandler(isDefault = true)
    public void onUnhandled(Object event) {
        LOG.warning("Ignoring unexpected broker event: " + event);
    }
}
