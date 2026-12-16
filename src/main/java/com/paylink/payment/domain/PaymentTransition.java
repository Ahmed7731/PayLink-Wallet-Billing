package com.paylink.payment.domain;

import com.paylink.payment.api.PaymentStatus;
import java.time.Instant;
import java.util.UUID;

/** One row of the payment history. Stored in the table payment_transition. */
public record PaymentTransition(long id, UUID paymentId, PaymentStatus fromStatus, PaymentStatus toStatus,
                                String reason, Instant createdAt) {
}
