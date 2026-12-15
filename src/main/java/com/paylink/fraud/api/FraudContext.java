package com.paylink.fraud.api;

import com.paylink.common.Money;
import java.util.UUID;

/**
 * What the fraud rules need to know about the payment being checked.
 * billAmount is the amount of the bill without the fee. paymentId is the payment itself,
 * so that its own row is not counted twice.
 */
public record FraudContext(UUID accountId, Money billAmount, UUID paymentId) {
}
