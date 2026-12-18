package com.paylink.accounts.api;

/** The kinds of ledger entries (decision A-09 of the requirements). */
public enum EntryType {
    TOPUP,
    HOLD,
    RELEASE,
    CHARGE,
    FEE_INCOME,
    COMMISSION,
    BILLER_PAYABLE,
    REFUND
}
