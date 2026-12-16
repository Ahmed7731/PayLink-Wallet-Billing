package com.paylink.biller.infrastructure.scheduling;

import com.paylink.biller.api.RetryCommand;
import com.paylink.biller.application.RetryScheduler;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class SpringRetryScheduler implements RetryScheduler {

    private final ScheduledExecutorService executor = Executors.newScheduledThreadPool(2);

    @Override
    public void schedule(RetryCommand command, Instant runAt) {
        long delayMs = Math.max(0, Duration.between(Instant.now(), runAt).toMillis());
        executor.schedule(command::execute, delayMs, TimeUnit.MILLISECONDS);
    }
}