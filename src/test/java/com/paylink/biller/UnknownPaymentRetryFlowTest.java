package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.biller.application.BillerSettings;
import com.paylink.biller.application.PaymentUnknownListener;
import com.paylink.common.config.ConfigProvider;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.payment.api.PaymentService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentUnknownListenerTest {

    @Test
    void unknownEventSchedulesThreeRetriesAt1_5_15Minutes() {
        UUID paymentId = UUID.randomUUID();
        ManualRetryScheduler scheduler = new ManualRetryScheduler();
        BillerSettings settings = new BillerSettings(new ConfigProvider() {
            @Override public String get(String key) {
                return "unknown.retry_minutes".equals(key) ? "1,5,15" : "10";
            }
        });
        PaymentUnknownListener listener = new PaymentUnknownListener(null, settings, scheduler, null);

        Instant before = Instant.now();
        listener.onPaymentUnknown(new PaymentUnknown(paymentId, "PL-1", UUID.randomUUID(), before));

        assertEquals(3, scheduler.scheduled().size());
        org.junit.jupiter.api.Assertions.assertTrue(
                scheduler.scheduled().get(0).runAt().isAfter(before.plus(Duration.ofSeconds(55))));
        org.junit.jupiter.api.Assertions.assertTrue(
                scheduler.scheduled().get(1).runAt().isAfter(before.plus(Duration.ofMinutes(4))));
        org.junit.jupiter.api.Assertions.assertTrue(
                scheduler.scheduled().get(2).runAt().isAfter(before.plus(Duration.ofMinutes(14))));
    }
}