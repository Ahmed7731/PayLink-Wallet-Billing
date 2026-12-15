package com.paylink.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.notifications.infrastructure.InMemoryNotificationRepository;
import com.paylink.notifications.support.FakeSender;
import com.paylink.notifications.support.MutableClock;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Hard case 5: the SMS provider is down when a payment completes. The payment
 * still completes, the SMS is retried, and it is finally marked undelivered.
 *
 * <p>This version uses a small stand-in for Payment Processing. The same
 * scenario must also be run against the real payment service (see
 * docs/test-matrix.md) once it publishes its result through the publisher.
 */
class HardCase5SmsDownTest {

    /** Stand-in: a payment that publishes its result after its state is saved. */
    private static final class StandInPayment {
        private final UUID id = UUID.randomUUID();
        private final UUID accountId = UUID.randomUUID();
        private String state = "SentToBiller";

        void billerConfirms(PaymentEventPublisher publisher) {
            state = "Completed";
            publisher.publish(PaymentEvent.completed(
                    id, accountId, new BigDecimal("350.00"), new BigDecimal("352.50")));
        }
    }

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final FakeSender sms = new FakeSender();
    private final FakeSender push = new FakeSender();
    private final PaymentEventPublisher publisher = new PaymentEventPublisher();
    private final NotificationService service = new NotificationService(
            repository,
            Map.of(Channel.SMS, sms, Channel.PUSH, push),
            NotificationTemplates.defaults(),
            clock);

    @Test
    void paymentStillCompletesWhenTheSmsProviderIsDownAndTheSmsEndsUndelivered() {
        sms.setDown(true);
        publisher.subscribe(service);
        StandInPayment payment = new StandInPayment();

        payment.billerConfirms(publisher);

        assertEquals("Completed", payment.state);
        assertEquals(1, push.delivered().size());

        for (int retry = 1; retry <= 3; retry++) {
            clock.advance(Duration.ofMinutes(1));
            service.retryFailed();
        }

        assertEquals("Completed", payment.state);
        Notification smsNotification = repository.findByPaymentId(payment.id).stream()
                .filter(n -> n.channel() == Channel.SMS)
                .findFirst()
                .orElseThrow();
        assertEquals(NotificationStatus.UNDELIVERED, smsNotification.status());
        assertEquals(4, smsNotification.attempts());
    }
}
