package com.paylink.accounts.api;

/** SYSTEM wallets belong to PayLink itself (for example fee income) and have no account. */
public enum WalletType {
    CUSTOMER,
    AGENT,
    SYSTEM
}
