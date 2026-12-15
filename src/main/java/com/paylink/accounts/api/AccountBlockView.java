package com.paylink.accounts.api;

import java.time.Instant;
import java.util.UUID;

/** A block on an account. A block with no end time lasts until support unblocks the account. */
public record AccountBlockView(long id, UUID accountId, BlockSource source, String reason, Instant blockedAt,
                               Instant blockedUntil, boolean active) {
}
