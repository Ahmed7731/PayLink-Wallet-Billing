package com.paylink.notifications.domain;

/** Where a notification is in its life: waiting, delivered, or given up. */
public enum NotificationStatus {
    PENDING,
    SENT,
    UNDELIVERED
}
