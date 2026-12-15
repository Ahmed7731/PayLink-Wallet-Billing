package com.paylink.accounts.api;

/** A hold is ACTIVE until the payment completes (CAPTURED) or fails (RELEASED). */
public enum HoldStatus {
    ACTIVE,
    CAPTURED,
    RELEASED
}
