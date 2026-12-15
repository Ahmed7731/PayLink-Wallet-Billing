package com.paylink.accounts.api;

import java.time.Instant;
import java.util.UUID;

/** A customer's request to become VERIFIED. An admin approves or rejects it. */
public record VerificationRequestView(long id, UUID accountId, VerificationStatus status, Instant requestedAt,
                                      Instant decidedAt) {
}
