package com.paylink.payment.domain;

import com.paylink.payment.api.RefundStatus;
import java.time.Instant;
import java.util.UUID;

/** A request to give back the money of a completed payment. Stored in the table refund_request (FR-27). */
public record RefundRequest(long id, UUID paymentId, UUID requestedBy, RefundStatus status, String reason,
                            String decisionReason, Instant requestedAt, Instant decidedAt) {
}
