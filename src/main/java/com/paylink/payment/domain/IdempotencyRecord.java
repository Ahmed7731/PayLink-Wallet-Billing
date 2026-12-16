package com.paylink.payment.domain;

import java.util.UUID;

/**
 * One idempotency key of one customer, with the payment it created and the fingerprint of the request details.
 * The database makes (account_id, idempotency_key) unique, so two requests that arrive together cannot both create
 * a payment (FR-10, decision D-08).
 */
public record IdempotencyRecord(long id, UUID accountId, UUID paymentId, String idempotencyKey,
                                String requestFingerprint) {
}
