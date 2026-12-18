package com.paylink.payment.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** One payment as the API shows it. billAmount is the bill, totalAmount is the bill plus the fee. */
public record PaymentView(UUID id, String reference, UUID accountId, UUID agentId, long billerServiceId,
                          Long inquiryId, String billerReference, Money billAmount, Money feeAmount,
                          Money totalAmount, PaymentStatus status, String failureReason, Instant createdAt,
                          Instant updatedAt) {
    @JsonProperty("statusMessage")
    public String statusMessage() {
        return switch (status) {
            case UNKNOWN -> "Your payment is still being processed. Please do not pay again.";
            case FAILED, REFUNDED -> failureReason;
            case COMPLETED -> "Payment completed. Reference: " + reference;
            default -> null;
        };
    }
}
