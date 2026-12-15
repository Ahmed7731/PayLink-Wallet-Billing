package com.paylink.accounts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.InsufficientFundsException;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.common.Money;
import com.paylink.support.WalletFixture;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * Hard case 4 of the brief: two payments from the same wallet arrive at the same moment and the balance covers
 * only one. One succeeds, the other is refused, and the balance never goes negative.
 */
class HardCase4ConcurrentReservationsTest {

    private static final String ACTOR = "payment-service";

    /** Runs all tasks at the same moment and returns how many held the money and how many were refused. */
    private int[] runTogether(WalletFixture fixture, UUID wallet, String amount, int threads) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Boolean> task = () -> {
                ready.countDown();
                go.await();
                try {
                    fixture.service.reserve(wallet, UUID.randomUUID(), Money.of(amount), ACTOR);
                    return true;
                } catch (InsufficientFundsException e) {
                    return false;
                }
            };
            results.add(pool.submit(task));
        }
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        go.countDown();
        int succeeded = 0;
        int refused = 0;
        for (Future<Boolean> result : results) {
            try {
                if (result.get(20, TimeUnit.SECONDS)) {
                    succeeded++;
                } else {
                    refused++;
                }
            } catch (ExecutionException e) {
                throw new AssertionError("unexpected error: " + e.getCause(), e.getCause());
            }
        }
        pool.shutdown();
        return new int[] {succeeded, refused};
    }

    @Test
    void twoPaymentsAtTheSameMomentOnlyOneSucceeds() throws Exception {
        for (int round = 0; round < 200; round++) {
            WalletFixture fixture = new WalletFixture();
            UUID wallet = fixture.walletWithBalance("400.00");

            int[] outcome = runTogether(fixture, wallet, "352.50", 2);

            assertEquals(1, outcome[0], "round " + round + ": exactly one payment may succeed");
            assertEquals(1, outcome[1], "round " + round + ": exactly one payment must be refused");
            WalletBalance balance = fixture.service.getBalance(wallet);
            assertEquals(Money.of("47.50"), balance.available());
            assertEquals(Money.of("352.50"), balance.held());
        }
    }

    @Test
    void manyPaymentsNeverSpendMoreThanTheBalance() throws Exception {
        WalletFixture fixture = new WalletFixture();
        UUID wallet = fixture.walletWithBalance("1000.00");

        int[] outcome = runTogether(fixture, wallet, "300.00", 20);

        assertEquals(3, outcome[0], "1000.00 covers exactly three holds of 300.00");
        assertEquals(17, outcome[1]);
        WalletBalance balance = fixture.service.getBalance(wallet);
        assertEquals(Money.of("100.00"), balance.available());
        assertEquals(Money.of("900.00"), balance.held());
        assertFalse(balance.available().isNegative());
    }
}
