package com.paylink.notifications.domain;

/**
 * Payment results that a customer is told about. There is no value for the
 * Unknown state on purpose: no message is sent while the result is unknown.
 */
public enum PaymentEventType {
    COMPLETED,
    FAILED
}
