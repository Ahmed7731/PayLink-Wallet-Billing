package com.paylink.notifications.infrastructure;

import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.PaymentRefunded;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.common.events.broker.BrokerTopology;
import com.paylink.notifications.domain.PaymentEvent;
import com.paylink.notifications.domain.PaymentEventPublisher;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentView;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consumes the paylink.notifications queue and turns the common payment events into
 * notifications.domain.PaymentEvent, publishing them through PaymentEventPublisher so that
 * NotificationService (Observer) sends SMS and PUSH.
 *
 * PaymentCompleted / PaymentFailed do not carry billAmount, so the saved PaymentView is loaded
 * through PaymentService (payment.api) to fill billAmount and totalAmount.
 */
@Component
@RabbitListener(queues = BrokerTopology.NOTIFICATIONS_QUEUE)
public class NotificationRabbitListener {

    private static final Logger LOG = Logger.getLogger(NotificationRabbitListener.class.getName());

    private final PaymentEventPublisher publisher;
    private final PaymentService paymentService;

    public NotificationRabbitListener(PaymentEventPublisher publisher, PaymentService paymentService) {
        this.publisher = publisher;
        this.paymentService = paymentService;
    }

    @RabbitHandler
    public void onCompleted(PaymentCompleted event) {
        PaymentView payment = load(event.paymentId());
        if (payment == null) {
            return;
        }
        publisher.publish(PaymentEvent.completed(
                payment.id(),
                payment.accountId(),
                payment.billAmount().amount(),
                payment.totalAmount().amount()));
    }

    @RabbitHandler
    public void onFailed(PaymentFailed event) {
        PaymentView payment = load(event.paymentId());
        if (payment == null) {
            return;
        }
        String reason = event.reason() == null || event.reason().isBlank()
                ? "The payment failed"
                : event.reason();
        publisher.publish(PaymentEvent.failed(
                payment.id(),
                payment.accountId(),
                payment.billAmount().amount(),
                payment.totalAmount().amount(),
                reason));
    }

    @RabbitHandler
    public void onUnknown(PaymentUnknown event) {
        // FR-22: no customer message while the outcome is unknown.
    }

    @RabbitHandler
    public void onRefunded(PaymentRefunded event) {
        // The failure message is sent by onFailed; refund does not send a second message.
    }

    private PaymentView load(UUID paymentId) {
        try {
            return paymentService.getPayment(paymentId);
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "Could not load payment " + paymentId + " for notification", ex);
            return null;
        }
    }
}