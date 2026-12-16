package com.paylink.biller;

import com.paylink.biller.api.RetryCommand;
import com.paylink.biller.application.RetryScheduler;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Test scheduler that records commands instead of waiting real minutes. */
class ManualRetryScheduler implements RetryScheduler {

    record Scheduled(RetryCommand command, Instant runAt) {
    }

    private final List<Scheduled> scheduled = new ArrayList<>();

    @Override
    public void schedule(RetryCommand command, Instant runAt) {
        scheduled.add(new Scheduled(command, runAt));
    }

    List<Scheduled> scheduled() {
        return scheduled;
    }
}