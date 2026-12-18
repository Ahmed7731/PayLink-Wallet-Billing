package com.paylink.notifications.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** A final payment result published by Payment Processing. */
public record PaymentEvent(
        UUID paymentId,
        UUID accountId,
        PaymentEventType type,
        BigDecimal billAmount,
        BigDecimal totalAmount,
        String reason) {

    public PaymentEvent {
        Objects.requireNonNull(paymentId, "paymentId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(billAmount, "billAmount");
        Objects.requireNonNull(totalAmount, "totalAmount");
        if (type == PaymentEventType.FAILED && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A failed payment event needs a reason");
        }
    }

    public static PaymentEvent completed(
            UUID paymentId, UUID accountId, BigDecimal billAmount, BigDecimal totalAmount) {
        return new PaymentEvent(
                paymentId, accountId, PaymentEventType.COMPLETED, billAmount, totalAmount, null);
    }

    public static PaymentEvent failed(
            UUID paymentId,
            UUID accountId,
            BigDecimal billAmount,
            BigDecimal totalAmount,
            String reason) {
        return new PaymentEvent(
                paymentId, accountId, PaymentEventType.FAILED, billAmount, totalAmount, reason);
    }
}
