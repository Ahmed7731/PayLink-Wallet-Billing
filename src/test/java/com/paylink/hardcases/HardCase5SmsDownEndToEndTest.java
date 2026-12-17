package com.paylink.hardcases;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.accounts.api.AccountView;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.common.events.PaymentCompleted;
import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.Notification;
import com.paylink.notifications.domain.NotificationService;
import com.paylink.notifications.domain.NotificationStatus;
import com.paylink.notifications.domain.NotificationTemplates;
import com.paylink.notifications.domain.PaymentEvent;
import com.paylink.notifications.domain.PaymentEventPublisher;
import com.paylink.notifications.infrastructure.InMemoryNotificationRepository;
import com.paylink.notifications.support.FakeSender;
import com.paylink.notifications.support.MutableClock;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.support.PaymentFixture;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Hard case 5 against the real PaymentServiceImpl: when the SMS provider is down,
 * the payment still completes, the push message is delivered, and the SMS is retried
 * 3 times before ending as UNDELIVERED.
 */
class HardCase5SmsDownEndToEndTest {

    @Test
    void realPaymentCompletesEvenWhenSmsProviderIsDown() {
        PaymentFixture fixture = new PaymentFixture();
        AccountView sara = fixture.customer("1000.00");
        BillerServiceView electricity = fixture.electricityService();

        MutableClock notificationClock = new MutableClock(Instant.parse("2026-12-15T10:00:00Z"));
        InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
        FakeSender sms = new FakeSender();
        FakeSender push = new FakeSender();
        sms.setDown(true);
        PaymentEventPublisher notificationPublisher = new PaymentEventPublisher();
        NotificationService notifications = new NotificationService(
                repository,
                Map.of(Channel.SMS, sms, Channel.PUSH, push),
                NotificationTemplates.defaults(),
                notificationClock);
        notificationPublisher.subscribe(notifications);

        InquiryView inquiry = fixture.payments.inquire(new InquiryCommand(
                sara.id(),
                electricity.id(),
                Map.of("meterNumber", "12345678"),
                Money.ZERO,
                "sara"));
        PaymentView paid = fixture.payments.pay(new InitiatePaymentCommand(
                sara.id(),
                null,
                inquiry.inquiryReference(),
                "hardcase5-key-1",
                "sara"));

        assertEquals(PaymentStatus.COMPLETED, paid.status());
        assertEquals("647.50", fixture.available(sara).amount().toPlainString());

        PaymentCompleted completedEvent = fixture.events.events().stream()
                .filter(PaymentCompleted.class::isInstance)
                .map(PaymentCompleted.class::cast)
                .findFirst()
                .orElseThrow();

        notificationPublisher.publish(PaymentEvent.completed(
                completedEvent.paymentId(),
                completedEvent.accountId(),
                paid.billAmount().amount(),
                completedEvent.totalAmount().amount()));

        assertEquals(1, push.delivered().size());
        assertEquals(0, sms.delivered().size());

        for (int retry = 1; retry <= 3; retry++) {
            notificationClock.advance(Duration.ofMinutes(1));
            notifications.retryFailed();
        }

        assertEquals(PaymentStatus.COMPLETED, fixture.payments.getPayment(paid.id()).status());
        Notification smsNotification = repository.findByPaymentId(paid.id()).stream()
                .filter(n -> n.channel() == Channel.SMS)
                .findFirst()
                .orElseThrow();
        assertEquals(NotificationStatus.UNDELIVERED, smsNotification.status());
        assertEquals(4, smsNotification.attempts());
    }
}
