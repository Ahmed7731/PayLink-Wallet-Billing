package com.paylink.payment.application;

/** What a biller said about one call. There is no fourth answer: a biller that says nothing is UNKNOWN (FR-13). */
public enum BillerOutcome {
    CONFIRMED,
    REFUSED,
    UNKNOWN
}
