package com.paylink.notifications.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.common.Money;
import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.PaymentRefunded;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.notifications.domain.PaymentEvent;
import com.paylink.notifications.domain.PaymentEventPublisher;
import com.paylink.notifications.domain.PaymentEventType;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotificationRabbitListenerTest {

    private final PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
    private final PaymentService paymentService = mock(PaymentService.class);
    private final NotificationRabbitListener listener =
            new NotificationRabbitListener(publisher, paymentService);

    private PaymentView view(UUID paymentId, UUID accountId, String bill, String total, PaymentStatus status) {
        return new PaymentView(paymentId, "PL-1", accountId, null, 1L, null, "REF-1",
                Money.of(bill), Money.of("2.50"), Money.of(total),
                status, null, Instant.now(), Instant.now());
    }

    @Test
    void completedEventPublishesNotificationEventWithAmounts() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        when(paymentService.getPayment(paymentId)).thenReturn(
                view(paymentId, accountId, "350.00", "352.50", PaymentStatus.COMPLETED));

        listener.onCompleted(new PaymentCompleted(paymentId, "PL-1", accountId,
                Money.of("352.50"), "ELECTROCO", Instant.now()));

        ArgumentCaptor<PaymentEvent> captor = ArgumentCaptor.forClass(PaymentEvent.class);
        verify(publisher).publish(captor.capture());
        PaymentEvent event = captor.getValue();
        assertEquals(paymentId, event.paymentId());
        assertEquals(accountId, event.accountId());
        assertEquals(PaymentEventType.COMPLETED, event.type());
        assertEquals("350.00", event.billAmount().toPlainString());
        assertEquals("352.50", event.totalAmount().toPlainString());
    }

    @Test
    void failedEventPublishesNotificationEventWithReason() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        when(paymentService.getPayment(paymentId)).thenReturn(
                view(paymentId, accountId, "350.00", "352.50", PaymentStatus.REFUNDED));

        listener.onFailed(new PaymentFailed(paymentId, "PL-1", accountId,
                "Biller refused the payment", Instant.now()));

        ArgumentCaptor<PaymentEvent> captor = ArgumentCaptor.forClass(PaymentEvent.class);
        verify(publisher).publish(captor.capture());
        PaymentEvent event = captor.getValue();
        assertEquals(PaymentEventType.FAILED, event.type());
        assertEquals("Biller refused the payment", event.reason());
    }

    @Test
    void failedEventFallsBackWhenReasonIsBlank() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        when(paymentService.getPayment(paymentId)).thenReturn(
                view(paymentId, accountId, "350.00", "352.50", PaymentStatus.REFUNDED));

        listener.onFailed(new PaymentFailed(paymentId, "PL-1", accountId, " ", Instant.now()));

        ArgumentCaptor<PaymentEvent> captor = ArgumentCaptor.forClass(PaymentEvent.class);
        verify(publisher).publish(captor.capture());
        assertEquals("The payment failed", captor.getValue().reason());
    }

    @Test
    void unknownAndRefundedEventsAreIgnored() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        listener.onUnknown(new PaymentUnknown(paymentId, "PL-1", accountId, Instant.now()));
        listener.onRefunded(new PaymentRefunded(paymentId, "PL-1", accountId,
                Money.of("352.50"), Instant.now()));

        verify(publisher, never()).publish(any());
    }

    @Test
    void missingPaymentIsLoggedAndPublisherNotCalled() {
        UUID paymentId = UUID.randomUUID();
        when(paymentService.getPayment(paymentId)).thenThrow(new RuntimeException("not found"));

        listener.onCompleted(new PaymentCompleted(paymentId, "PL-1", UUID.randomUUID(),
                Money.of("352.50"), "ELECTROCO", Instant.now()));

        verify(publisher, never()).publish(any());
    }
}