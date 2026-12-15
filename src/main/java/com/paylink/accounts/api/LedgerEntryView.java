package com.paylink.accounts.api;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** One row of the ledger. Amounts are signed: money leaving a bucket is negative. */
public record LedgerEntryView(long id, UUID walletId, UUID paymentId, Bucket bucket, EntryType entryType,
                              Money amount, String reason, String reference, Instant createdAt) {
}
