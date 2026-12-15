package com.paylink.accounts.domain;

import com.paylink.accounts.api.Bucket;
import com.paylink.accounts.api.EntryType;
import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** One saved ledger row. Rows are never edited or deleted. Stored in the table ledger_entry. */
public record LedgerEntry(long id, UUID walletId, UUID paymentId, UUID agentId, Bucket bucket, EntryType entryType,
                          Money amount, String reason, String reference, String topUpSource, String createdBy,
                          Instant createdAt) {
}
