package com.paylink.accounts.api;

/** Every ledger row moves money in one of the two parts of a wallet. */
public enum Bucket {
    AVAILABLE,
    HELD
}
