package com.paylink.billercatalog.api;

import com.paylink.common.Money;

/**
 * An admin changes a service. A null value keeps the current one. The new range applies to payments created
 * after the change (FR-6 scenario 2).
 */
public record UpdateServiceCommand(String name, Money minAmount, Money maxAmount) {
}
