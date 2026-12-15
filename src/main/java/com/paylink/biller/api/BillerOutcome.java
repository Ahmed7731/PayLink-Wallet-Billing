package com.paylink.biller.api;

/** Normalized outcome of any biller call, independent of protocol. */
public enum BillerOutcome {
    CONFIRMED,
    REFUSED,
    ACCEPTED,
    UNKNOWN
}