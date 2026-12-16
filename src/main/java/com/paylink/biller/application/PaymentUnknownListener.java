package com.paylink.biller.application;

import com.paylink.common.events.PaymentUnknown;
import com.paylink.payment.api.PaymentService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * When a payment becomes Unknown, schedules the 3 status re-queries after 1, 5 and 15 minutes (FR-13).
 */
@Component
public class PaymentUnknownListener {

    private final PaymentService paymentService;
    private final BillerSettings settings;
    private final RetryScheduler scheduler;
    private final StatusQueryRetryRecorder recorder;

    public PaymentUnknownListener(
            PaymentService paymentService,
            BillerSettings settings,
            RetryScheduler scheduler,
            StatusQueryRetryRecorder recorder) {
        this.paymentService = paymentService;
        this.settings = settings;
        this.scheduler = scheduler;
        this.recorder = recorder;
    }

    @EventListener
    public void onPaymentUnknown(PaymentUnknown event) {
        schedule(event.paymentId());
    }

    public void schedule(UUID paymentId) {
        List<Duration> delays = settings.retryDelays();
        Instant base = Instant.now();
        int attempt = 1;
        for (Duration delay : delays) {
            if (attempt > 3) {
                break;
            }
            Instant runAt = base.plus(delay);
            StatusQueryRetry command = new StatusQueryRetry(
                    paymentId, attempt, runAt, paymentService, recorder);
            scheduler.schedule(command, runAt);
            attempt++;
        }
    }
}