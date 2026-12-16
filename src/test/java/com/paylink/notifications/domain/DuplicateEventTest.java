package com.paylink.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.notifications.infrastructure.InMemoryNotificationRepository;
import com.paylink.notifications.support.FakeSender;
import com.paylink.notifications.support.MutableClock;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The same payment result published twice must not send the customer two messages. */
class DuplicateEventTest {

    private final UUID paymentId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final FakeSender sms = new FakeSender();
    private final FakeSender push = new FakeSender();
    private final NotificationService service = new NotificationService(
            repository,
            Map.of(Channel.SMS, sms, Channel.PUSH, push),
            NotificationTemplates.defaults(),
            new MutableClock(Instant.parse("2026-12-12T10:00:00Z")));

    @Test
    void aReplayedEventSendsNothingNew() {
        PaymentEvent event = PaymentEvent.completed(
                paymentId, accountId, new BigDecimal("350.00"), new BigDecimal("352.50"));

        service.onPaymentEvent(event);
        service.onPaymentEvent(event);

        assertEquals(1, sms.calls());
        assertEquals(1, push.calls());
        assertEquals(2, repository.findByPaymentId(paymentId).size());
    }
}
