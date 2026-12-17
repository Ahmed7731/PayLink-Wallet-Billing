package com.paylink.notifications.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.common.Money;
import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.PaymentRefunded;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.Notification;
import com.paylink.notifications.domain.NotificationService;
import com.paylink.notifications.domain.NotificationStatus;
import com.paylink.notifications.domain.NotificationTemplates;
import com.paylink.notifications.domain.PaymentEventPublisher;
import com.paylink.notifications.support.FakeSender;
import com.paylink.notifications.support.MutableClock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationRabbitListenerTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-15T10:00:00Z"));
    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final FakeSender sms = new FakeSender();
    private final FakeSender push = new FakeSender();
    private final PaymentEventPublisher publisher = new PaymentEventPublisher();
    private final NotificationService service = new NotificationService(
            repository,
            Map.of(Channel.SMS, sms, Channel.PUSH, push),
            NotificationTemplates.defaults(),
            clock);
    private final NotificationRabbitListener listener = new NotificationRabbitListener(publisher);

    @BeforeEach
    void setUp() {
        publisher.subscribe(service);
    }

    @Test
    void completedBrokerEventTriggersSmsAndPushNotifications() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        listener.onPaymentCompleted(new PaymentCompleted(
                paymentId, "PAY-100", accountId, Money.of("352.50"), "ELECTROCO", clock.instant()));

        assertEquals(1, sms.delivered().size());
        assertEquals(1, push.delivered().size());
        assertTrue(sms.delivered().get(0).contains("352.50"));
        List<Notification> saved = repository.findByPaymentId(paymentId);
        assertEquals(2, saved.size());
        assertTrue(saved.stream().allMatch(n -> n.status() == NotificationStatus.SENT));
    }

    @Test
    void failedBrokerEventTriggersNotificationsWithReason() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        listener.onPaymentFailed(new PaymentFailed(
                paymentId, "PAY-101", accountId, "AquaCo refused the payment", clock.instant()));

        assertEquals(1, sms.delivered().size());
        assertEquals(1, push.delivered().size());
        assertTrue(sms.delivered().get(0).contains("AquaCo refused the payment"));
    }

    @Test
    void unknownAndRefundedBrokerEventsDoNotSendCustomerNotifications() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        listener.onPaymentUnknown(new PaymentUnknown(paymentId, "PAY-102", accountId, clock.instant()));
        listener.onPaymentRefunded(new PaymentRefunded(
                paymentId, "PAY-102", accountId, Money.of("352.50"), clock.instant()));

        assertTrue(sms.delivered().isEmpty());
        assertTrue(push.delivered().isEmpty());
        assertTrue(repository.findByPaymentId(paymentId).isEmpty());
    }
}
