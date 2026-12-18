package com.paylink.biller.api;

import java.util.Map;

/**
 * One adapter per biller implements this (FR-15).
 * Payment Processing calls only these methods and never sees JSON or XML.
 * queryStatus returns UNKNOWN on inconclusive answers so the FR-13 retry loop keeps the hold.
 */
public interface BillerAdapter {

    InquiryResult inquiry(Map<String, String> customerInput);

    PaymentResult pay(BillerRequest request);

    PaymentResult queryStatus(String billerReference);
}