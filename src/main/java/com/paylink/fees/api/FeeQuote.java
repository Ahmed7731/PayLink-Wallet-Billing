package com.paylink.fees.api;

import com.paylink.common.Money;

/**
 * The price of one bill before the customer pays it (FR-8, FR-16): the bill, the service fee and the total that
 * will leave the wallet. strategy names the rule that was used, so the quote can be explained.
 */
public record FeeQuote(Money billAmount, Money feeAmount, Money totalAmount, String strategy,
                       boolean promotionApplied) {
}
