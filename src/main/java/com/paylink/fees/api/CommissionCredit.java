package com.paylink.fees.api;

import com.paylink.common.Money;

/**
 * The commission of one completed payment (FR-17). newRecord is false when the payment already had a commission,
 * so the caller must not credit the agent wallet a second time.
 */
public record CommissionCredit(Money amount, boolean newRecord) {
}
