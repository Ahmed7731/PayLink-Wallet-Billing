package com.paylink.payment.domain;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * What the biller said a bill costs, with the fee and the total of that moment, and until when the customer may
 * pay it. Stored in the table bill_inquiry. An inquiry moves no money (FR-8).
 */
public record BillInquiry(long id, String inquiryReference, UUID accountId, long billerServiceId, String inputValues,
                          Money billAmount, Money feeAmount, Money totalAmount, Instant createdAt, Instant expiresAt) {
}
