package com.paylink.payment.api;

import java.time.Instant;
import java.util.UUID;

/** A refund request of a completed payment and the decision of support (FR-27). */
public record RefundRequestView(long id, UUID paymentId, UUID requestedBy, RefundStatus status, String reason,
                                String decisionReason, Instant requestedAt, Instant decidedAt) {
}
