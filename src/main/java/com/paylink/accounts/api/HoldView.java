package com.paylink.accounts.api;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** Money reserved for one payment. */
public record HoldView(UUID id, UUID walletId, UUID paymentId, Money amount, HoldStatus status, Instant createdAt,
                       Instant releasedAt) {
}
