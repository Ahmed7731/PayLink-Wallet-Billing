package com.paylink.biller.application;

import com.paylink.biller.api.RetryCommand;
import java.time.Instant;

/** Schedules a RetryCommand to run at a specific time. */
public interface RetryScheduler {

    void schedule(RetryCommand command, Instant runAt);
}