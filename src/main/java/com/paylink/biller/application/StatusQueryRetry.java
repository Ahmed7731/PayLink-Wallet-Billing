package com.paylink.biller.application;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.api.RetryCommand;
import java.time.Instant;

/**
 * One scheduled status re-query for an Unknown payment (FR-13).
 * attemptNumber is 1, 2 or 3 for the 1, 5 and 15 minute retries.
 */
public class StatusQueryRetry implements RetryCommand {

    private final BillerAdapter adapter;
    private final String billerReference;
    private final int attemptNumber;
    private final Instant scheduledAt;

    private Instant executedAt;
    private String result;

    public StatusQueryRetry(
            BillerAdapter adapter,
            String billerReference,
            int attemptNumber,
            Instant scheduledAt) {
        this.adapter = adapter;
        this.billerReference = billerReference;
        this.attemptNumber = attemptNumber;
        this.scheduledAt = scheduledAt;
    }

    @Override
    public void execute() {
        PaymentResult outcome = adapter.queryStatus(billerReference);
        this.executedAt = Instant.now();
        this.result = outcome.outcome().name();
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