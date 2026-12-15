package com.paylink.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.notifications.infrastructure.InMemoryNotificationRepository;
import com.paylink.notifications.support.FakeSender;
import com.paylink.notifications.support.MutableClock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationServiceTest {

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

    private PaymentEvent completed() {
        return PaymentEvent.completed(
                paymentId, accountId, new BigDecimal("350.00"), new BigDecimal("352.50"));
    }

    @Test
    void completedPaymentSendsSmsAndPushWithAmountAndTotal() {
        service.onPaymentEvent(completed());

        assertEquals(1, sms.delivered().size());
        assertEquals(1, push.delivered().size());
        assertTrue(sms.delivered().get(0).contains("350.00"));
        assertTrue(sms.delivered().get(0).contains("352.50"));
        assertTrue(push.delivered().get(0).contains("352.50"));
        List<Notification> saved = repository.findByPaymentId(paymentId);
        assertEquals(2, saved.size());
        assertTrue(saved.stream().allMatch(n -> n.status() == NotificationStatus.SENT));
    }

    @Test
    void failedPaymentSendsSmsAndPushWithTheReason() {
        service.onPaymentEvent(PaymentEvent.failed(
                paymentId,
                accountId,
                new BigDecimal("350.00"),
                new BigDecimal("352.50"),
                "Biller refused the payment"));

        assertTrue(sms.delivered().get(0).contains("Biller refused the payment"));
        assertTrue(push.delivered().get(0).contains("Biller refused the payment"));
    }

    @Test
    void smsProviderDownDoesNotThrowAndLeavesTheMessagePending() {
        sms.setDown(true);

        service.onPaymentEvent(completed());

        assertEquals(1, push.delivered().size());
        Notification smsNotification = repository.findByPaymentId(paymentId).stream()
                .filter(n -> n.channel() == Channel.SMS)
                .findFirst()
                .orElseThrow();
        assertEquals(NotificationStatus.PENDING, smsNotification.status());
        assertEquals(1, smsNotification.attempts());
    }

    @Test
    void missingSenderForAChannelIsTreatedAsAFailedAttempt() {
        NotificationService onlySms = new NotificationService(
                repository, Map.of(Channel.SMS, sms), NotificationTemplates.defaults(), clock);

        onlySms.onPaymentEvent(completed());

        Notification pushNotification = repository.findByPaymentId(paymentId).stream()
                .filter(n -> n.channel() == Channel.PUSH)
                .findFirst()
                .orElseThrow();
        assertEquals(NotificationStatus.PENDING, pushNotification.status());
    }
}
