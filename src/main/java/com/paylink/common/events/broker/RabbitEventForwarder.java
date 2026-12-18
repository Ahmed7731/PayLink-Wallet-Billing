package com.paylink.common.events.broker;

import com.paylink.common.events.DomainEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Step 2 of the event-driven evolution: every event that a module publishes with EventPublisher is also sent to the
 * broker, but only after the database transaction has been committed, so a rolled-back payment is never announced.
 * When there is no transaction the event is sent at once.
 *
 * If the broker is down the payment is not affected: the failure is logged and the event is lost.
 * An outbox table is the planned fix (ADR 0004).
 */
@Component
public class RabbitEventForwarder {

    private static final System.Logger LOG = System.getLogger(RabbitEventForwarder.class.getName());

    private final BrokerSender sender;

    public RabbitEventForwarder(BrokerSender sender) {
        this.sender = sender;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void forward(DomainEvent event) {
        try {
            sender.send(BrokerTopology.EXCHANGE, event.eventType(), event);
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.ERROR,
                    "Event " + event.eventType() + " could not be sent to the broker", e);
        }
    }
}