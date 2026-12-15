package com.paylink.accounts.domain;

import com.paylink.accounts.api.VerificationStatus;
import java.time.Instant;
import java.util.UUID;

/** Stored in the table verification_request. */
public record VerificationRequest(long id, UUID accountId, VerificationStatus status, Long decidedBy,
                                  Instant requestedAt, Instant decidedAt) {
}
