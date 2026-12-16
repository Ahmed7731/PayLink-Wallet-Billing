package com.paylink.payment.api;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * A bill inquiry (FR-8): what the biller says is due, the fee and the total, and until when the customer may pay
 * it. No money moves and no hold is created.
 */
public record InquiryView(long id, String inquiryReference, UUID accountId, long billerServiceId,
                          String inputValues, Money billAmount, Money feeAmount, Money totalAmount,
                          Instant createdAt, Instant expiresAt) {
}
