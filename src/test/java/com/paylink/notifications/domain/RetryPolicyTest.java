package com.paylink.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    @Test
    void defaultsAreThreeRetriesAndOneMinute() {
        RetryPolicy policy = RetryPolicy.defaults();

        assertEquals(3, policy.maxRetries());
        assertEquals(Duration.ofMinutes(1), policy.retryDelay());
    }

    @Test
    void negativeValuesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new RetryPolicy(-1, Duration.ofMinutes(1)));
        assertThrows(IllegalArgumentException.class,
                () -> new RetryPolicy(3, Duration.ofSeconds(-1)));
    }
}
