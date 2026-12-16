package com.paylink.payment.api;

import java.time.Instant;
import java.util.UUID;

/** One row of the payment history: from which state to which state, when, and why (FR-11). */
public record PaymentTransitionView(long id, UUID paymentId, PaymentStatus fromStatus, PaymentStatus toStatus,
                                    String reason, Instant createdAt) {
}
