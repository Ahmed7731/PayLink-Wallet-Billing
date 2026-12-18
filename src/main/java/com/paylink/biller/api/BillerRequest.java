package com.paylink.biller.api;

import com.paylink.common.Money;

/**
 * Input for calling a biller's pay() operation.
 * amount is the bill amount only (not the fee); PayLink holds bill + fee in the wallet.
 */
public record BillerRequest(
        String paymentReference,
        String idempotencyKey,
        Money amount,
        String billId,
        String callbackUrl
) {
    public BillerRequest {
        if (paymentReference == null || paymentReference.isBlank()) {
            throw new IllegalArgumentException("paymentReference is required");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }
        if (amount == null || !amount.isPositive()) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (billId == null || billId.isBlank()) {
            throw new IllegalArgumentException("billId is required");
        }
    }
}