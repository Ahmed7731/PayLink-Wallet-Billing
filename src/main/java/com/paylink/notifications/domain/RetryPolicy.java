package com.paylink.notifications.domain;

import java.time.Duration;

/**
 * How often and how long a failed notification is retried (FR-23).
 *
 * @param maxRetries retries after the first attempt, so 3 means 4 attempts in total
 * @param retryDelay minimum wait between two attempts of the same message
 */
public record RetryPolicy(int maxRetries, Duration retryDelay) {

    public RetryPolicy {
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must not be negative");
        }
        if (retryDelay == null || retryDelay.isNegative()) {
            throw new IllegalArgumentException("retryDelay must not be negative");
        }
    }

    /** The brief's rule: 3 retries. The 1 minute delay is a team assumption (A-30). */
    public static RetryPolicy defaults() {
        return new RetryPolicy(3, Duration.ofMinutes(1));
    }
}
