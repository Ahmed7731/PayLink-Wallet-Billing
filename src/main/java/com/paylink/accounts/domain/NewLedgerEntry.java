package com.paylink.accounts.domain;

import com.paylink.accounts.api.Bucket;
import com.paylink.accounts.api.EntryType;
import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** A ledger row that is about to be saved. The store gives it an id. */
public record NewLedgerEntry(UUID walletId, UUID paymentId, UUID agentId, Bucket bucket, EntryType entryType,
                             Money amount, String reason, String reference, String topUpSource, String createdBy,
                             Instant createdAt) {
}
