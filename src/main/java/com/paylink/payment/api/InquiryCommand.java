package com.paylink.payment.api;

import com.paylink.common.Money;
import java.util.Map;
import java.util.UUID;

/**
 * A customer asks what a bill costs. inputs holds the values of the fields of the service, for example the meter
 * number. amount is the amount of a mobile top-up, which the customer types (decision A-16); other billers take
 * the amount from the bill.
 */
public record InquiryCommand(UUID accountId, long billerServiceId, Map<String, String> inputs, Money amount,
                             String actor) {
}
