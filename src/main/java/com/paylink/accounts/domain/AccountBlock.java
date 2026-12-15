package com.paylink.accounts.domain;

import com.paylink.accounts.api.BlockSource;
import java.time.Instant;
import java.util.UUID;

/** A block on an account. Stored in the table account_block. blockedUntil null means until unblocked. */
public record AccountBlock(long id, UUID accountId, BlockSource source, String reason, Instant blockedAt,
                           Instant blockedUntil, Long unblockedBy) {

    public boolean isActiveAt(Instant now) {
        return blockedUntil == null || blockedUntil.isAfter(now);
    }
}
