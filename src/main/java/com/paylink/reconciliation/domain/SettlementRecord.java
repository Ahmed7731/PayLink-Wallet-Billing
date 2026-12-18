package com.paylink.reconciliation.domain;

import com.paylink.common.Money;

/** One line of a settlement file: biller reference, amount and result. */
public record SettlementRecord(
        long id,
        long settlementFileId,
        String billerReference,
        Money amount,
        String status
) {
}