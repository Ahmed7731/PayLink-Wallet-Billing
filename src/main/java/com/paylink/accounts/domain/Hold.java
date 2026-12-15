package com.paylink.accounts.domain;

import com.paylink.accounts.api.HoldStatus;
import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** Money reserved for one payment. Stored in the table hold. */
public record Hold(UUID id, UUID walletId, UUID paymentId, Money amount, HoldStatus status, Instant createdAt,
                   Instant releasedAt) {
}
