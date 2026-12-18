package com.paylink.reconciliation.api;

import com.paylink.common.Money;

/** One line of a biller settlement file before it is stored. */
public record SettlementRecordInput(String billerReference, Money amount, String status) {

    public SettlementRecordInput {
        if (billerReference == null || billerReference.isBlank()) {
            throw new IllegalArgumentException("billerReference is required");
        }
        if (amount == null) {
            throw new IllegalArgumentException("amount is required");
        }
        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException("status is required");
        }
    }
}