package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.api.RetryCommand;
import com.paylink.biller.payments.api.PaymentStateService;
import java.time.Instant;
import java.util.UUID;

/**
 * One scheduled status re-query for an Unknown payment (FR-13).
 * attemptNumber is 1, 2 or 3 for the 1, 5 and 15 minute retries.
 */
public class StatusQueryRetry implements RetryCommand {

    private final UUID paymentId;
    private final String billerReference;
    private final int attemptNumber;
    private final Instant scheduledAt;
    private final BillerAdapter adapter;
    private final PaymentStateService paymentStateService;
    private final StatusQueryRetryRecorder recorder;

    private Instant executedAt;
    private String result;

    public StatusQueryRetry(
            UUID paymentId,
            String billerReference,
            int attemptNumber,
            Instant scheduledAt,
            BillerAdapter adapter,
            PaymentStateService paymentStateService,
            StatusQueryRetryRecorder recorder) {
        this.paymentId = paymentId;
        this.billerReference = billerReference;
        this.attemptNumber = attemptNumber;
        this.scheduledAt = scheduledAt;
        this.adapter = adapter;
        this.paymentStateService = paymentStateService;
        this.recorder = recorder;
    }

    @Override
    public void execute() {
        // Stop remaining retries if the payment already reached a final state.
        if (!paymentStateService.isUnknown(paymentId)) {
            return;
        }

        PaymentResult outcome = adapter.queryStatus(billerReference);
        this.executedAt = Instant.now();
        this.result = outcome.outcome().name();

        if (recorder != null) {
            recorder.record(paymentId, attemptNumber, scheduledAt, executedAt, result);
        }

        if (outcome.outcome() == BillerOutcome.CONFIRMED
                || outcome.outcome() == BillerOutcome.REFUSED) {
            paymentStateService.applyBillerOutcome(
                    paymentId, outcome.outcome(), billerReference, outcome.reason());
        }
        // UNKNOWN: stay Unknown; next retry or reconciliation handles it.
    }

    public int attemptNumber() {
        return attemptNumber;
    }

    public Instant scheduledAt() {
        return scheduledAt;
    }

    public Instant executedAt() {
        return executedAt;
    }

    public String result() {
        return result;
    }
}