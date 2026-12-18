package com.paylink.payment.application;

import com.paylink.common.events.EventPublisher;
import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.PaymentRefunded;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.payment.domain.Payment;
import java.time.Clock;

/**
 * Sends the four payment events of docs/events.md. It is the only place that builds them, so the payload stays the
 * same for every listener.
 *
 * The caller sends an event only after the database transaction of the change has been committed (ADR 0002): a
 * payment that rolled back must not be announced.
 */
public class PaymentEventPublisher {

    private final EventPublisher publisher;
    private final Clock clock;

    public PaymentEventPublisher(EventPublisher publisher, Clock clock) {
        this.publisher = publisher;
        this.clock = clock;
    }

    public void completed(Payment payment, String billerCode) {
        publisher.publish(new PaymentCompleted(payment.id(), payment.reference(), payment.accountId(),
                payment.billAmount(), payment.totalAmount(), billerCode, clock.instant()));
    }

    public void failed(Payment payment, String reason) {
        publisher.publish(new PaymentFailed(payment.id(), payment.reference(), payment.accountId(),
                payment.billAmount(), payment.totalAmount(), reason,
                clock.instant()));
    }

    public void unknown(Payment payment) {
        publisher.publish(new PaymentUnknown(payment.id(), payment.reference(), payment.accountId(),
                clock.instant()));
    }

    public void refunded(Payment payment) {
        publisher.publish(new PaymentRefunded(payment.id(), payment.reference(), payment.accountId(),
                payment.totalAmount(), clock.instant()));
    }
}
