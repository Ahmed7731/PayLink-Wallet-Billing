package com.paylink.biller.application;

import java.time.Instant;
import java.util.UUID;

/** Persists each status re-query attempt into status_query_retry (V6). */
public interface StatusQueryRetryRecorder {

    void record(UUID paymentId, int attemptNumber, Instant scheduledAt, Instant executedAt, String result);
}