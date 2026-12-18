package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.api.RetryCommand;
import com.paylink.biller.infrastructure.scheduling.SpringRetryScheduler;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SpringRetrySchedulerTest {

    private SpringRetryScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new SpringRetryScheduler();
    }

    @AfterEach
    void tearDown() throws Exception {
        Field field = SpringRetryScheduler.class.getDeclaredField("executor");
        field.setAccessible(true);
        ScheduledExecutorService executor = (ScheduledExecutorService) field.get(scheduler);
        executor.shutdownNow();
    }

    @Test
    void commandScheduledInThePastRunsImmediately() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        RetryCommand command = latch::countDown;

        scheduler.schedule(command, Instant.now().minusSeconds(1));

        assertTrue(latch.await(2, TimeUnit.SECONDS), "command should execute immediately");
    }

    @Test
    void commandScheduledInTheFutureRunsAfterTheDelay() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        RetryCommand command = latch::countDown;
        long start = System.nanoTime();

        scheduler.schedule(command, Instant.now().plusMillis(250));

        assertTrue(latch.await(3, TimeUnit.SECONDS), "command should execute");
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertTrue(elapsedMs >= 150,
                "command should wait for the scheduled time, elapsed " + elapsedMs + " ms");
    }

    @Test
    void multipleCommandsExecute() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(3);
        AtomicInteger executed = new AtomicInteger();
        RetryCommand command = () -> {
            executed.incrementAndGet();
            latch.countDown();
        };

        scheduler.schedule(command, Instant.now());
        scheduler.schedule(command, Instant.now().plusMillis(50));
        scheduler.schedule(command, Instant.now().plusMillis(100));

        assertTrue(latch.await(3, TimeUnit.SECONDS));
        assertEquals(3, executed.get());
    }

    @Test
    void aFailingCommandDoesNotStopLaterCommands() throws InterruptedException {
        CountDownLatch second = new CountDownLatch(1);

        scheduler.schedule(() -> {
            throw new IllegalStateException("boom");
        }, Instant.now());
        scheduler.schedule(second::countDown, Instant.now().plusMillis(50));

        assertTrue(second.await(3, TimeUnit.SECONDS),
                "a command that throws must not prevent other scheduled commands");
    }
}