package com.paylink.payment.api;

import java.util.UUID;

/**
 * A customer pays a bill he already asked about (FR-9). The idempotencyKey identifies this payment attempt: the
 * same key returns the same payment and never moves money twice (FR-10). agentId is set when an agent pays for
 * the customer (FR-17).
 */
public record InitiatePaymentCommand(UUID accountId, UUID agentId, String inquiryReference, String idempotencyKey,
                                     String actor) {
}
