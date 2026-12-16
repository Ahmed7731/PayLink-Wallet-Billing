package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.payments.api.PaymentStateService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Sends a payment to the biller with the 10-second timeout rule and schedules
 * 3 status re-queries (Command pattern) when the outcome is Unknown/ACCEPTED.
 */
public class PaymentTimeoutService {

    private final PaymentStateService paymentStateService;
    private final BillerSettings settings;
    private final RetryScheduler scheduler;
    private final StatusQueryRetryRecorder recorder;

    public PaymentTimeoutService(
            PaymentStateService paymentStateService,
            BillerSettings settings,
            RetryScheduler scheduler,
            StatusQueryRetryRecorder recorder) {
        this.paymentStateService = paymentStateService;
        this.settings = settings;
        this.scheduler = scheduler;
        this.recorder = recorder;
    }

    public PaymentResult sendAndHandleTimeout(
            UUID paymentId,
            BillerAdapter adapter,
            BillerRequest request) {

        paymentStateService.markSentToBiller(paymentId, request.paymentReference());

        PaymentResult result;
        try {
            result = adapter.pay(request);
        } catch (RuntimeException timeoutOrNetworkError) {
            // Adapters catch RestClientException -> UNKNOWN, this is a safety fallback.
            result = PaymentResult.unknown(request.paymentReference());
        }

        if (result.outcome() == BillerOutcome.CONFIRMED
                || result.outcome() == BillerOutcome.REFUSED) {
            paymentStateService.applyBillerOutcome(
                    paymentId, result.outcome(), result.billerReference(), result.reason());
            return result;
        }

        // ACCEPTED (TopUpNet) or UNKNOWN (timeout/inconclusive)
        String reference = result.billerReference() != null
                ? result.billerReference()
                : request.paymentReference();

        paymentStateService.markUnknown(
                paymentId, reference, "No definitive answer within 10 second timeout");
        scheduleRetries(paymentId, reference, adapter);
        return result;
    }

    public List<Instant> scheduleRetries(
            UUID paymentId,
            String billerReference,
            BillerAdapter adapter) {

        List<Duration> delays = settings.retryDelays();
        Instant base = Instant.now();
        List<Instant> scheduledTimes = new ArrayList<>();

        int attempt = 1;
        for (Duration delay : delays) {
            if (attempt > 3) {
                break;
            }
            Instant runAt = base.plus(delay);
            scheduledTimes.add(runAt);
            StatusQueryRetry command = new StatusQueryRetry(
                    paymentId,
                    billerReference,
                    attempt,
                    runAt,
                    adapter,
                    paymentStateService,
                    recorder);
            scheduler.schedule(command, runAt);
            attempt++;
        }
        return scheduledTimes;
    }
}