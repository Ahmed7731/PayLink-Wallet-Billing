package com.paylink.notifications.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** One message to one customer on one channel, and what happened to it. */
public final class Notification {

    private final UUID id;
    private final UUID paymentId;
    private final UUID accountId;
    private final Channel channel;
    private final String message;
    private final Instant createdAt;
    private NotificationStatus status;
    private int attempts;
    private Instant lastAttemptAt;

    private Notification(
            UUID id,
            UUID paymentId,
            UUID accountId,
            Channel channel,
            String message,
            NotificationStatus status,
            int attempts,
            Instant lastAttemptAt,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.paymentId = Objects.requireNonNull(paymentId, "paymentId");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.channel = Objects.requireNonNull(channel, "channel");
        this.message = Objects.requireNonNull(message, "message");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.status = Objects.requireNonNull(status, "status");
        this.attempts = attempts;
        this.lastAttemptAt = lastAttemptAt;
    }

    private Notification(
            UUID paymentId, UUID accountId, Channel channel, String message, Instant createdAt) {
        this(UUID.randomUUID(), paymentId, accountId, channel, message,
                NotificationStatus.PENDING, 0, null, createdAt);
    }

    /** Rebuilds a stored notification from the repository. */
    public static Notification restore(
            UUID id,
            UUID paymentId,
            UUID accountId,
            Channel channel,
            String message,
            NotificationStatus status,
            int attempts,
            Instant lastAttemptAt,
            Instant createdAt) {
        return new Notification(id, paymentId, accountId, channel, message,
                status, attempts, lastAttemptAt, createdAt);
    }

    public static Notification create(
            UUID paymentId, UUID accountId, Channel channel, String message, Instant now) {
        return new Notification(paymentId, accountId, channel, message, now);
    }

    public void markSent(Instant now) {
        attempts++;
        lastAttemptAt = now;
        status = NotificationStatus.SENT;
    }

    /** Records a failed attempt. After the first try plus maxRetries retries it gives up. */
    public void recordFailure(Instant now, int maxRetries) {
        attempts++;
        lastAttemptAt = now;
        if (attempts > maxRetries) {
            status = NotificationStatus.UNDELIVERED;
        }
    }

    public UUID id() {
        return id;
    }

    public UUID paymentId() {
        return paymentId;
    }

    public UUID accountId() {
        return accountId;
    }

    public Channel channel() {
        return channel;
    }

    public String message() {
        return message;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public NotificationStatus status() {
        return status;
    }

    public int attempts() {
        return attempts;
    }

    public Instant lastAttemptAt() {
        return lastAttemptAt;
    }
}