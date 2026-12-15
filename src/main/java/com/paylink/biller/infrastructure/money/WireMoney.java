package com.paylink.biller.infrastructure.money;

import com.paylink.common.ApiException;
import com.paylink.common.Money;
import java.math.BigDecimal;

/**
 * Converts between com.paylink.common.Money and the two-decimal wire string used by mock billers.
 * Money already enforces scale(2, HALF_UP), and this helper guarantees wire format never uses scientific notation.
 */
public final class WireMoney {

    private WireMoney() {
    }

    public static String toWire(Money money) {
        if (money == null) {
            throw new IllegalArgumentException("money is required");
        }
        return money.amount().toPlainString();
    }

    public static Money fromWire(String text) {
        if (text == null || text.isBlank()) {
            throw ApiException.unprocessable("INVALID_BILLER_AMOUNT", "Biller returned an empty amount");
        }
        try {
            return Money.of(new BigDecimal(text.trim()));
        } catch (NumberFormatException e) {
            throw ApiException.unprocessable("INVALID_BILLER_AMOUNT", "Invalid biller amount: " + text);
        }
    }
}