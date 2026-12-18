package com.paylink.notifications.domain;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Subject of the Observer pattern. Payment Processing publishes a result here
 * after the payment state is saved. A failing observer is logged and skipped,
 * so it can never roll back a payment or stop the other observers.
 */
public class PaymentEventPublisher {

    private static final Logger LOG = Logger.getLogger(PaymentEventPublisher.class.getName());

    private final List<PaymentObserver> observers = new CopyOnWriteArrayList<>();

    public void subscribe(PaymentObserver observer) {
        observers.add(Objects.requireNonNull(observer, "observer"));
    }

    public void unsubscribe(PaymentObserver observer) {
        observers.remove(observer);
    }

    /** Broker delivery retries a storage failure rather than acknowledging and losing the event. */
    public void publishForBroker(PaymentEvent event) {
        Objects.requireNonNull(event, "event");
        for (PaymentObserver observer : observers) {
            observer.onPaymentEvent(event);
        }
    }

    public void publish(PaymentEvent event) {
        Objects.requireNonNull(event, "event");
        for (PaymentObserver observer : observers) {
            try {
                observer.onPaymentEvent(event);
            } catch (RuntimeException ex) {
                LOG.log(Level.WARNING, "Observer failed for payment " + event.paymentId(), ex);
            }
        }
    }
}
