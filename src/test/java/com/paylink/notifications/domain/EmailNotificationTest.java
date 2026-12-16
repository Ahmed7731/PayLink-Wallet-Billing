package com.paylink.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.notifications.infrastructure.InMemoryNotificationRepository;
import com.paylink.notifications.support.FakeSender;
import com.paylink.notifications.support.MutableClock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmailNotificationTest {

    private final UUID paymentId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-15T10:00:00Z"));
    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final FakeSender sms = new FakeSender();
    private final FakeSender email = new FakeSender();
    private final FakeSender push = new FakeSender();
    private final NotificationService service = new NotificationService(
            repository,
            Map.of(Channel.SMS, sms, Channel.EMAIL, email, Channel.PUSH, push),
            NotificationTemplates.defaults(),
            clock);

    private PaymentEvent completed() {
        return PaymentEvent.completed(
                paymentId, accountId, new BigDecimal("350.00"), new BigDecimal("352.50"));
    }

    @Test
    void completedPaymentAlsoSendsAnEmailWithAmountAndTotal() {
        service.onPaymentEvent(completed());

        assertEquals(1, email.delivered().size());
        assertTrue(email.delivered().get(0).contains("350.00"));
        assertTrue(email.delivered().get(0).contains("352.50"));
        assertEquals(3, repository.findByPaymentId(paymentId).size());
    }

    @Test
    void failedPaymentEmailHasTheReason() {
        service.onPaymentEvent(PaymentEvent.failed(
                paymentId,
                accountId,
                new BigDecimal("350.00"),
                new BigDecimal("352.50"),
                "Biller refused the payment"));

        assertEquals(1, email.delivered().size());
        assertTrue(email.delivered().get(0).contains("Biller refused the payment"));
    }

    @Test
    void emailProviderDownDoesNotStopSmsAndPush() {
        email.setDown(true);

        service.onPaymentEvent(completed());

        assertEquals(1, sms.delivered().size());
        assertEquals(1, push.delivered().size());
        Notification emailNotification = repository.findByPaymentId(paymentId).stream()
                .filter(n -> n.channel() == Channel.EMAIL)
                .findFirst()
                .orElseThrow();
        assertEquals(NotificationStatus.PENDING, emailNotification.status());
    }
}
