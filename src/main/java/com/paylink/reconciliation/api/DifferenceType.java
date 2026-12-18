package com.paylink.reconciliation.api;

/** Kinds of difference between a settlement record and PayLink's records (FR-26). */
public enum DifferenceType {
    /** The settlement file lists a payment PayLink does not have. */
    MISSING_IN_PAYLINK,
    /** PayLink has a completed payment the settlement file does not list. */
    MISSING_IN_SETTLEMENT,
    /** The biller reference matches but the amount differs. */
    AMOUNT_MISMATCH,
    /** The settlement file lists a payment PayLink has as Failed or Refunded (hard case 7). */
    SETTLEMENT_CONTRADICTS_FAILED,
    /** The amounts match but the status in the file contradicts PayLink's status. */
    STATUS_MISMATCH,
    /** The same biller reference appears more than once in one settlement file. */
    DUPLICATE_SETTLEMENT_LINE
}