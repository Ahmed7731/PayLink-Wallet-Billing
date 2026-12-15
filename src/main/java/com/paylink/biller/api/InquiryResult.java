package com.paylink.biller.api;

import com.paylink.common.Money;
import java.util.Map;

/**
 * Normalized result of a bill inquiry (FR-8).
 * billId is the biller's own bill/reference (not PayLink's inquiryReference).
 */
public record InquiryResult(String billId, Money billAmount, String currency, Map<String, String> raw) {

    public InquiryResult {
        if (billId == null || billId.isBlank()) {
            throw new IllegalArgumentException("billId is required");
        }
        if (billAmount == null) {
            throw new IllegalArgumentException("billAmount is required");
        }
        currency = currency == null ? Money.CURRENCY : currency;
        raw = raw == null ? Map.of() : Map.copyOf(raw);
    }

    public static InquiryResult of(String billId, Money billAmount) {
        return new InquiryResult(billId, billAmount, Money.CURRENCY, Map.of());
    }
}