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

/** FR-23: a failed message is tried again 3 times, then marked undelivered. */
class NotificationRetryTest {

    private final UUID paymentId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final FakeSender sms = new FakeSender();
    private final FakeSender push = new FakeSender();
    private final NotificationService service = new NotificationService(
            repository,
            Map.of(Channel.SMS, sms, Channel.PUSH, push),
            NotificationTemplates.defaults(),
            clock);

    private void publishCompleted() {
        service.onPaymentEvent(PaymentEvent.completed(
                paymentId, accountId, new BigDecimal("350.00"), new BigDecimal("352.50")));
    }

    private Notification smsNotification() {
        return repository.findByPaymentId(paymentId).stream()
                .filter(n -> n.channel() == Channel.SMS)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aFailedMessageIsRetriedThreeTimesThenMarkedUndelivered() {
        sms.setDown(true);
        publishCompleted();

        for (int retry = 1; retry <= 3; retry++) {
            clock.advance(Duration.ofMinutes(1));
            assertEquals(1, service.retryFailed());
        }

        assertEquals(4, smsNotification().attempts());
        assertEquals(NotificationStatus.UNDELIVERED, smsNotification().status());
        clock.advance(Duration.ofMinutes(1));
        assertEquals(0, service.retryFailed());
        assertEquals(4, sms.calls());
    }

    @Test
    void aRetryThatWorksMarksTheMessageSentAndStopsRetrying() {
        sms.failNext(2);
        publishCompleted();

        clock.advance(Duration.ofMinutes(1));
        service.retryFailed();
        clock.advance(Duration.ofMinutes(1));
        service.retryFailed();

        assertEquals(NotificationStatus.SENT, smsNotification().status());
        assertEquals(3, smsNotification().attempts());
        clock.advance(Duration.ofMinutes(1));
        assertEquals(0, service.retryFailed());
        assertEquals(1, sms.delivered().size());
    }

    @Test
    void nothingIsRetriedBeforeTheDelayHasPassed() {
        sms.setDown(true);
        publishCompleted();

        clock.advance(Duration.ofSeconds(30));

        assertEquals(0, service.retryFailed());
        assertEquals(1, sms.calls());
    }

    @Test
    void aMessageThatWasSentIsNeverSentAgain() {
        publishCompleted();

        clock.advance(Duration.ofMinutes(5));

        assertEquals(0, service.retryFailed());
        assertEquals(1, sms.calls());
        assertEquals(1, push.calls());
    }
}
