package com.paylink.biller.application;

import com.paylink.biller.api.RetryCommand;
import com.paylink.common.ApiException;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import java.time.Instant;
import java.util.UUID;

/** One scheduled status re-query for an Unknown payment (FR-13, Command pattern). */
public class StatusQueryRetry implements RetryCommand {

    private final UUID paymentId;
    private final int attemptNumber;
    private final Instant scheduledAt;
    private final PaymentService paymentService;
    private final StatusQueryRetryRecorder recorder;

    private Instant executedAt;
    private String result;

    public StatusQueryRetry(
            UUID paymentId,
            int attemptNumber,
            Instant scheduledAt,
            PaymentService paymentService,
            StatusQueryRetryRecorder recorder) {
        this.paymentId = paymentId;
        this.attemptNumber = attemptNumber;
        this.scheduledAt = scheduledAt;
        this.paymentService = paymentService;
        this.recorder = recorder;
    }

    @Override
    public void execute() {
        try {
            PaymentView current = paymentService.getPayment(paymentId);
            if (current.status() != PaymentStatus.UNKNOWN) {
                return;
            }
            PaymentView updated = paymentService.queryStatus(paymentId, "system-retry-" + attemptNumber);
            this.result = updated.status().name();
        } catch (ApiException e) {
            this.result = "IGNORED_" + e.code();
        } catch (RuntimeException e) {
            this.result = "ERROR";
        }
        this.executedAt = Instant.now();
        if (recorder != null) {
            recorder.record(paymentId, attemptNumber, scheduledAt, executedAt, result);
        }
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